package com.pulseport.buddy;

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
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs against a local MockWebServer that stands in for Gemini; the real provider is never called. */
@ExtendWith(OutputCaptureExtension.class)
class GeminiAiClientTest {

    private static final String API_KEY = "AIza-test-key-never-in-url-or-log";
    private static final AiClient.AiRequest REQUEST = new AiClient.AiRequest("system rules",
            List.of(new AiClient.Turn(true, "hi"), new AiClient.Turn(false, "hello!")), "aaj 45 min cardio kiya", true);

    private MockWebServer server;

    @BeforeEach
    void start() throws IOException {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void stop() throws IOException {
        server.shutdown();
    }

    private GeminiAiClient client(String key) {
        return new GeminiAiClient(new AiProperties(key, "gemini-test-flash", server.url("/").toString(), Duration.ofMillis(500),
                300, 0, null, null, null, null));
    }

    @Test
    void sendsTheKeyInTheHeaderOnlyAndReadsTheReply(CapturedOutput output) throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("""
                {"candidates":[{"content":{"parts":[{"text":"{\\"type\\":\\"TEXT\\",\\"reply\\":\\"Waah!\\"}"}]}}],
                 "usageMetadata":{"totalTokenCount":42}}
                """));

        AiClient.AiReply reply = client(API_KEY).generate(REQUEST);

        assertThat(reply.text()).isEqualTo("{\"type\":\"TEXT\",\"reply\":\"Waah!\"}");
        assertThat(reply.tokensUsed()).isEqualTo(42);
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/v1beta/models/gemini-test-flash:generateContent");
        assertThat(request.getRequestUrl().toString()).doesNotContain(API_KEY).doesNotContain("key=");
        assertThat(request.getHeader("x-goog-api-key")).isEqualTo(API_KEY);

        JsonNode body = new ObjectMapper().readTree(request.getBody().readUtf8());
        assertThat(body.toString()).doesNotContain(API_KEY);
        assertThat(body.at("/systemInstruction/parts/0/text").asText()).isEqualTo("system rules");
        assertThat(body.at("/contents/0/role").asText()).isEqualTo("user");
        assertThat(body.at("/contents/1/role").asText()).isEqualTo("model");
        assertThat(body.at("/contents/2/parts/0/text").asText()).isEqualTo("aaj 45 min cardio kiya");
        assertThat(body.at("/generationConfig/maxOutputTokens").asInt()).isEqualTo(300);
        assertThat(body.at("/generationConfig/responseMimeType").asText()).isEqualTo("application/json");
        assertThat(body.at("/generationConfig/thinkingConfig/thinkingBudget").asInt()).isZero();
        assertThat(output).doesNotContain(API_KEY);
    }

    @Test
    void rateLimitServerErrorsAndBlockedRepliesAreFailures(CapturedOutput output) {
        server.enqueue(new MockResponse().setResponseCode(429).setBody("{\"error\":{\"code\":429}}"));
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));
        server.enqueue(new MockResponse().setResponseCode(200).setBody("not json"));
        GeminiAiClient client = client(API_KEY);

        assertThatThrownBy(() -> client.generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class).hasMessageContaining("429");
        assertThatThrownBy(() -> client.generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class).hasMessageContaining("500");
        assertThatThrownBy(() -> client.generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class).hasMessageContaining("503");
        assertThatThrownBy(() -> client.generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class).hasMessageContaining("SAFETY");
        assertThatThrownBy(() -> client.generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class);
        assertThat(server.getRequestCount()).isEqualTo(5);
        assertThat(output).doesNotContain(API_KEY);
    }

    @Test
    void timeoutIsAFailure() {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

        assertThatThrownBy(() -> client(API_KEY).generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class)
                .hasMessageContaining("timed out");
    }

    @Test
    void missingKeyFailsWithoutCallingTheProvider() {
        assertThatThrownBy(() -> client("").generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class)
                .hasMessageContaining("not configured");
        assertThatThrownBy(() -> client(null).generate(REQUEST)).isInstanceOf(AiClient.AiUnavailableException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void propertiesNeverPrintTheKey() {
        assertThat(new AiProperties(API_KEY, null, null, null, null, null, null, null, null, null).toString())
                .doesNotContain(API_KEY).contains("<set>");
    }
}
