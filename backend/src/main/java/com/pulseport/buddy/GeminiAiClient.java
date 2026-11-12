package com.pulseport.buddy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Google Gemini generateContent over REST (D35): POST {baseUrl}/v1beta/models/{model}:generateContent.
 * The key travels only in the x-goog-api-key header, never in the URL, and is never logged. No retry:
 * a failure becomes a template fallback, which keeps the free quota and the request time small.
 */
@Slf4j
public class GeminiAiClient implements AiClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AiProperties properties;
    private final HttpClient client;
    private final URI endpoint;

    public GeminiAiClient(AiProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder()
                .connectTimeout(properties.timeout().compareTo(Duration.ofSeconds(5)) < 0 ? properties.timeout() : Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.endpoint = URI.create(properties.baseUrl().replaceAll("/+$", "") + "/v1beta/models/"
                + URLEncoder.encode(properties.model(), StandardCharsets.UTF_8) + ":generateContent");
    }

    @Override
    public AiReply generate(AiRequest request) {
        if (!properties.configured()) {
            throw new AiUnavailableException("AI provider is not configured");
        }
        HttpRequest httpRequest = HttpRequest.newBuilder(endpoint)
                .timeout(properties.timeout())
                .header("x-goog-api-key", properties.apiKey())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload(request)))
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw unavailable("timed out", e);
        } catch (IOException e) {
            throw unavailable("unreachable (" + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable("interrupted", e);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw unavailable("returned HTTP " + response.statusCode(), null);
        }
        try {
            JsonNode body = JSON.readTree(response.body());
            JsonNode text = body.at("/candidates/0/content/parts/0/text");
            if (!text.isTextual() || text.asText().isBlank()) {
                String reason = body.at("/promptFeedback/blockReason").asText(body.at("/candidates/0/finishReason").asText("no text"));
                throw unavailable("returned no reply (" + reason + ")", null);
            }
            return new AiReply(text.asText(), body.at("/usageMetadata/totalTokenCount").asInt(0));
        } catch (IOException e) {
            throw unavailable("returned an unreadable body", e);
        }
    }

    private AiUnavailableException unavailable(String reason, Throwable cause) {
        log.warn("Gemini ({}) {}", properties.model(), reason);
        return new AiUnavailableException("AI provider " + reason, cause);
    }

    String payload(AiRequest request) {
        ObjectNode root = JSON.createObjectNode();
        root.putObject("systemInstruction").putArray("parts").addObject().put("text", request.systemPrompt());
        ArrayNode contents = root.putArray("contents");
        for (Turn turn : request.history()) {
            addContent(contents, turn.fromMember() ? "user" : "model", turn.text());
        }
        addContent(contents, "user", request.userMessage());
        ObjectNode config = root.putObject("generationConfig");
        config.put("maxOutputTokens", request.maxOutputTokens() != null ? request.maxOutputTokens() : properties.maxOutputTokens());
        config.put("temperature", 0.7);
        if (request.json()) {
            config.put("responseMimeType", "application/json");
        }
        if (properties.thinkingBudget() != null) {
            config.putObject("thinkingConfig").put("thinkingBudget", properties.thinkingBudget());
        }
        return root.toString();
    }

    private static void addContent(ArrayNode contents, String role, String text) {
        ObjectNode content = contents.addObject();
        content.put("role", role);
        content.putArray("parts").addObject().put("text", text);
    }
}
