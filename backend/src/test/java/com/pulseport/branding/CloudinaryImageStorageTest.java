package com.pulseport.branding;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** M6.3: the Cloudinary client against a local MockWebServer; the real Cloudinary API is never called. */
@ExtendWith(OutputCaptureExtension.class)
class CloudinaryImageStorageTest {

    private static final String SECRET = "test-api-secret-never-sent";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-13T10:00:00Z"), ZoneOffset.UTC);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    private MockWebServer server;
    private CloudinaryImageStorage storage;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        storage = new CloudinaryImageStorage(new CloudinaryProperties("demo-cloud", "123456", SECRET,
                server.url("/").toString(), "pulseport", 512, Duration.ofSeconds(2)), CLOCK);
    }

    @AfterEach
    void stop() throws Exception {
        server.shutdown();
    }

    /** Form fields of a multipart body (text parts only). */
    private static Map<String, String> multipartFields(String body) {
        Map<String, String> fields = new TreeMap<>();
        Matcher m = Pattern.compile("name=\"([^\"]+)\"\r\n\r\n([^\r]*)\r\n").matcher(body);
        while (m.find()) {
            fields.put(m.group(1), m.group(2));
        }
        return fields;
    }

    private static String expectedSignature(Map<String, String> fields) {
        String payload = fields.entrySet().stream()
                .filter(e -> !e.getKey().equals("api_key") && !e.getKey().equals("signature") && !e.getKey().equals("file"))
                .map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("&"));
        return CloudinaryImageStorage.sha1Hex(payload + SECRET);
    }

    @Test
    void uploadIsSignedSendsTheImageAndReturnsTheHttpsUrl() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200)
                .setBody("{\"secure_url\":\"https://res.cloudinary.com/demo-cloud/image/upload/v1/pulseport/gyms/7/logo.png\"}"));

        String url = storage.upload("gyms/7/logo", PNG, "image/png");

        assertThat(url).isEqualTo("https://res.cloudinary.com/demo-cloud/image/upload/v1/pulseport/gyms/7/logo.png");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/v1_1/demo-cloud/image/upload");
        String body = request.getBody().readString(StandardCharsets.ISO_8859_1);
        Map<String, String> fields = multipartFields(body);
        assertThat(fields).containsEntry("public_id", "pulseport/gyms/7/logo").containsEntry("overwrite", "true")
                .containsEntry("invalidate", "true").containsEntry("transformation", "c_limit,h_512,w_512")
                .containsEntry("timestamp", String.valueOf(CLOCK.instant().getEpochSecond()))
                .containsEntry("api_key", "123456");
        assertThat(fields.get("signature")).isEqualTo(expectedSignature(fields));
        assertThat(body).contains("Content-Type: image/png").doesNotContain(SECRET);
        assertThat(request.getHeader("Authorization")).isNull();
        assertThat(request.getRequestUrl().toString()).doesNotContain(SECRET);
    }

    @Test
    void deleteIsSignedAndAcceptsNotFound() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{\"result\":\"not found\"}"));

        storage.delete("gyms/7/logo");

        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/v1_1/demo-cloud/image/destroy");
        Map<String, String> fields = Arrays.stream(request.getBody().readUtf8().split("&"))
                .map(p -> p.split("=", 2))
                .collect(Collectors.toMap(p -> p[0], p -> URLDecoder.decode(p[1], StandardCharsets.UTF_8), (a, b) -> a, TreeMap::new));
        assertThat(fields).containsEntry("public_id", "pulseport/gyms/7/logo").containsEntry("api_key", "123456");
        assertThat(fields.get("signature")).isEqualTo(expectedSignature(fields));
        assertThat(fields.values()).doesNotContain(SECRET);
    }

    @Test
    void refusalsTimeoutsAndPlainHttpUrlsFail(CapturedOutput output) {
        server.enqueue(new MockResponse().setResponseCode(400).setBody("{\"error\":{\"message\":\"Invalid image file\"}}"));
        assertThatThrownBy(() -> storage.upload("gyms/7/logo", PNG, "image/png"))
                .isInstanceOf(ImageStorage.ImageStorageException.class).hasMessageContaining("Invalid image file");

        server.enqueue(new MockResponse().setResponseCode(200).setBody("{\"secure_url\":\"http://insecure/logo.png\"}"));
        assertThatThrownBy(() -> storage.upload("gyms/7/logo", PNG, "image/png"))
                .isInstanceOf(ImageStorage.ImageStorageException.class);

        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        assertThatThrownBy(() -> storage.upload("gyms/7/logo", PNG, "image/png"))
                .isInstanceOf(ImageStorage.ImageStorageException.class);

        assertThat(output.getAll()).doesNotContain(SECRET);
    }

    @Test
    void withoutCredentialsNothingIsSent() {
        CloudinaryImageStorage unconfigured = new CloudinaryImageStorage(new CloudinaryProperties("", "", "",
                server.url("/").toString(), null, null, null), CLOCK);

        assertThat(unconfigured.configured()).isFalse();
        assertThatThrownBy(() -> unconfigured.upload("gyms/7/logo", PNG, "image/png"))
                .isInstanceOf(ImageStorage.ImageStorageException.class);
        assertThat(server.getRequestCount()).isZero();
        assertThat(new CloudinaryProperties("c", "key", SECRET, null, null, null, null).toString()).doesNotContain(SECRET).doesNotContain("key,");
    }
}
