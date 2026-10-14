package com.pulseport.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against a local MockWebServer that stands in for Brevo; the real Brevo API is never called.
 */
@ExtendWith(OutputCaptureExtension.class)
class BrevoApiEmailSenderTest {

    private static final String API_KEY = "xkeysib-test-key-never-logged";
    private static final String OTP = "482913";
    private static final EmailMessage OTP_EMAIL = new EmailMessage("asha@example.com",
            "PulsePort - Password Reset Verification Code", "Your 6-digit verification code is: " + OTP, true);

    private MockWebServer server;
    private BrevoApiEmailSender sender;

    @BeforeEach
    void start() throws IOException {
        server = new MockWebServer();
        server.start();
        sender = new BrevoApiEmailSender(new MailProperties(MailProvider.BREVO, "noreply@pulseport.com",
                "PulsePort", false, new MailProperties.Brevo(API_KEY, server.url("/").toString(),
                Duration.ofSeconds(2), Duration.ofMillis(500))));
    }

    @AfterEach
    void stop() throws IOException {
        server.shutdown();
    }

    @Test
    void sendsHtmlAndAttachmentsAsBase64() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"messageId\":\"<abc@brevo>\"}"));
        byte[] pdf = "%PDF-1.4 kit".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        sender.send(new EmailMessage("asha@example.com", "Welcome", "plain text", false, "<p>html</p>",
                java.util.List.of(new EmailMessage.EmailAttachment("welcome-kit.pdf", "application/pdf", pdf))));

        JsonNode body = new ObjectMapper().readTree(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
        assertThat(body.at("/textContent").asText()).isEqualTo("plain text");
        assertThat(body.at("/htmlContent").asText()).isEqualTo("<p>html</p>");
        assertThat(body.at("/attachment/0/name").asText()).isEqualTo("welcome-kit.pdf");
        assertThat(java.util.Base64.getDecoder().decode(body.at("/attachment/0/content").asText())).isEqualTo(pdf);
    }

    @Test
    void plainEmailsHaveNoHtmlOrAttachmentFields() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{}"));
        sender.send(OTP_EMAIL);
        JsonNode body = new ObjectMapper().readTree(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
        assertThat(body.has("htmlContent")).isFalse();
        assertThat(body.has("attachment")).isFalse();
    }

    @Test
    void sendsTheExpectedRequest(CapturedOutput output) throws Exception {
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"messageId\":\"<abc@brevo>\"}"));

        sender.send(OTP_EMAIL);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/v3/smtp/email");
        assertThat(request.getHeader("api-key")).isEqualTo(API_KEY);
        assertThat(request.getHeader("Content-Type")).startsWith("application/json");
        assertThat(request.getHeader("Accept")).isEqualTo("application/json");

        JsonNode body = new ObjectMapper().readTree(request.getBody().readUtf8());
        assertThat(body.at("/sender/email").asText()).isEqualTo("noreply@pulseport.com");
        assertThat(body.at("/sender/name").asText()).isEqualTo("PulsePort");
        assertThat(body.at("/to/0/email").asText()).isEqualTo("asha@example.com");
        assertThat(body.at("/subject").asText()).isEqualTo(OTP_EMAIL.subject());
        assertThat(body.at("/textContent").asText()).contains(OTP);

        assertThat(server.getRequestCount()).isEqualTo(1);
        assertThat(output).contains("accepted by Brevo for a***@example.com");
        assertNothingSecretLogged(output);
    }

    @Test
    void clientErrorIsNotRetried(CapturedOutput output) {
        server.enqueue(new MockResponse().setResponseCode(401)
                .setBody("{\"code\":\"unauthorized\",\"message\":\"Key not found\"}"));

        assertThatThrownBy(() -> sender.send(OTP_EMAIL))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("HTTP 401 (unauthorized)")
                .hasMessageNotContaining(API_KEY)
                .hasMessageNotContaining(OTP);
        assertThat(server.getRequestCount()).isEqualTo(1);
        assertNothingSecretLogged(output);
    }

    @Test
    void serverErrorIsRetriedOnce(CapturedOutput output) {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{}"));

        sender.send(OTP_EMAIL);

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(output).contains("retrying once");
        assertNothingSecretLogged(output);
    }

    @Test
    void repeatedServerErrorFails(CapturedOutput output) {
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(502));

        assertThatThrownBy(() -> sender.send(OTP_EMAIL))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("HTTP 502");
        assertThat(server.getRequestCount()).isEqualTo(2);
        assertNothingSecretLogged(output);
    }

    @Test
    void timeoutIsRetriedOnce(CapturedOutput output) {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{}"));

        sender.send(OTP_EMAIL);

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(output).contains("timed out");
        assertNothingSecretLogged(output);
    }

    @Test
    void repeatedTimeoutFails(CapturedOutput output) {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

        assertThatThrownBy(() -> sender.send(OTP_EMAIL))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("timed out");
        assertThat(server.getRequestCount()).isEqualTo(2);
        assertNothingSecretLogged(output);
    }

    @Test
    void masksRecipients() {
        assertThat(BrevoApiEmailSender.mask("asha@example.com")).isEqualTo("a***@example.com");
        assertThat(BrevoApiEmailSender.mask("@example.com")).isEqualTo("***");
        assertThat(BrevoApiEmailSender.mask(null)).isEqualTo("<none>");
    }

    @Test
    void neitherPropertiesNorMessagePrintSecrets() {
        MailProperties properties = new MailProperties(MailProvider.BREVO, "noreply@pulseport.com", null, false,
                new MailProperties.Brevo(API_KEY, null, null, null));

        assertThat(properties.toString()).doesNotContain(API_KEY).contains("apiKey=<set>");
        assertThat(OTP_EMAIL.toString()).doesNotContain(OTP).doesNotContain("asha@");
    }

    private static void assertNothingSecretLogged(CapturedOutput output) {
        assertThat(output.getAll()).doesNotContain(API_KEY).doesNotContain(OTP);
    }
}
