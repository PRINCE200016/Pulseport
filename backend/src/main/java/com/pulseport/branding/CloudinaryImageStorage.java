package com.pulseport.branding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Cloudinary Upload API over REST (M6.3; no SDK, to keep startup light like the Gemini client).
 * Requests are signed: SHA-1 of the alphabetically sorted parameters followed by the API secret
 * (Cloudinary "signed uploads"); the secret itself never leaves the server. Uploads overwrite the
 * same public id, invalidate the CDN copy and shrink the stored image to fit
 * {@link CloudinaryProperties#maxPixels()} (incoming transformation), so a logo stays small.
 */
@Slf4j
public class CloudinaryImageStorage implements ImageStorage {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CloudinaryProperties properties;
    private final HttpClient client;
    private final Clock clock;

    public CloudinaryImageStorage(CloudinaryProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.client = HttpClient.newBuilder().connectTimeout(properties.timeout()).version(HttpClient.Version.HTTP_1_1).build();
    }

    @Override
    public boolean configured() {
        return properties.configured();
    }

    @Override
    public String upload(String publicId, byte[] image, String contentType) {
        return upload(publicId, image, contentType, properties.maxPixels());
    }

    @Override
    public String upload(String publicId, byte[] image, String contentType, int maxPixels) {
        Map<String, String> params = signed(Map.of(
                "public_id", fullId(publicId),
                "overwrite", "true",
                "invalidate", "true",
                "transformation", "c_limit,h_" + maxPixels + ",w_" + maxPixels));
        String boundary = "pulseport-" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream(image.length + 2048);
        params.forEach((name, value) -> part(body, boundary, "Content-Disposition: form-data; name=\"" + name + "\"",
                value.getBytes(StandardCharsets.UTF_8)));
        part(body, boundary, "Content-Disposition: form-data; name=\"file\"; filename=\"logo\"\r\nContent-Type: " + contentType,
                image);
        body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        JsonNode reply = send(HttpRequest.newBuilder(endpoint("upload"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())), "upload");
        String url = reply.path("secure_url").asText("");
        if (!url.startsWith("https://")) {
            throw new ImageStorageException("Cloudinary upload returned no HTTPS URL");
        }
        return url;
    }

    @Override
    public void delete(String publicId) {
        Map<String, String> params = signed(Map.of("public_id", fullId(publicId), "invalidate", "true"));
        String form = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        // "not found" is a successful answer ({"result":"not found"}), so a missing image is fine
        send(HttpRequest.newBuilder(endpoint("destroy"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)), "delete");
    }

    private String fullId(String publicId) {
        return properties.folder() + "/" + publicId;
    }

    private URI endpoint(String action) {
        return URI.create(properties.baseUrl().replaceAll("/+$", "") + "/v1_1/"
                + URLEncoder.encode(properties.cloudName(), StandardCharsets.UTF_8) + "/image/" + action);
    }

    /** Adds timestamp, api_key and signature. */
    Map<String, String> signed(Map<String, String> params) {
        if (!properties.configured()) {
            throw new ImageStorageException("Image storage is not configured");
        }
        TreeMap<String, String> toSign = new TreeMap<>(params);
        toSign.put("timestamp", String.valueOf(clock.instant().getEpochSecond()));
        String payload = toSign.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("&"));
        Map<String, String> all = new TreeMap<>(toSign);
        all.put("api_key", properties.apiKey());
        all.put("signature", sha1Hex(payload + properties.apiSecret()));
        return all;
    }

    static String sha1Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode send(HttpRequest.Builder request, String what) {
        HttpResponse<String> response;
        try {
            response = client.send(request.timeout(properties.timeout()).header("Accept", "application/json").build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ImageStorageException("Cloudinary " + what + " failed (" + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ImageStorageException("Cloudinary " + what + " interrupted", e);
        }
        JsonNode body;
        try {
            body = JSON.readTree(response.body());
        } catch (IOException e) {
            body = JSON.createObjectNode();
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            // The error message names the problem (e.g. invalid image); it never contains credentials
            String message = body.at("/error/message").asText("HTTP " + response.statusCode());
            log.warn("Cloudinary {} refused: HTTP {} {}", what, response.statusCode(), message);
            throw new ImageStorageException("Cloudinary " + what + " refused: " + message);
        }
        return body;
    }

    private static void part(ByteArrayOutputStream out, String boundary, String headers, byte[] content) {
        out.writeBytes(("--" + boundary + "\r\n" + headers + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(content);
        out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }
}
