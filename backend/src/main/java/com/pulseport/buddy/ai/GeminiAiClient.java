package com.pulseport.buddy.ai;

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
import java.nio.charset.StandardCharsets;

/**
 * Google Gemini over its REST API ({@code models/{model}:generateContent}), D35. The key travels only
 * in the {@code x-goog-api-key} header, never in the URL, and is never logged; neither are prompts or
 * answers. One attempt per call (the 10 s budget leaves no room for retries); any failure becomes
 * {@link AiUnavailableException}.
 */
@Slf4j
public class GeminiAiClient implements AiClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AiProperties properties;
    private final HttpClient client;

    public GeminiAiClient(AiProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder().connectTimeout(properties.timeout()).version(HttpClient.Version.HTTP_1_1).build();
    }

    @Override
    public AiReply generate(AiRequest request) {
        if (!properties.hasKey()) {
            throw new AiUnavailableException("no API key");
        }
        HttpResponse<String> response;
        try {
            response = client.send(buildRequest(request), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            log.warn("Gemini call failed: {}", e.getClass().getSimpleName());
            throw new AiUnavailableException("network: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("interrupted");
        }
        if (response.statusCode() != 200) {
            log.warn("Gemini answered HTTP {}", response.statusCode());
            throw new AiUnavailableException("HTTP " + response.statusCode());
        }
        return parse(response.body());
    }

    HttpRequest buildRequest(AiRequest request) {
        String url = properties.baseUrl().replaceAll("/+$", "") + "/v1beta/models/"
                + URLEncoder.encode(properties.model(), StandardCharsets.UTF_8) + ":generateContent";
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(properties.timeout())
                .header("x-goog-api-key", properties.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body(request), StandardCharsets.UTF_8))
                .build();
    }

    static String body(AiRequest request) {
        ObjectNode root = JSON.createObjectNode();
        root.putObject("systemInstruction").putArray("parts").addObject().put("text", request.systemInstruction());
        ArrayNode contents = root.putArray("contents");
        for (Turn turn : request.turns()) {
            ObjectNode content = contents.addObject();
            content.put("role", turn.role() == Role.USER ? "user" : "model");
            content.putArray("parts").addObject().put("text", turn.text());
        }
        ObjectNode config = root.putObject("generationConfig");
        config.put("maxOutputTokens", request.maxOutputTokens());
        config.put("temperature", 0.7);
        if (request.json()) {
            config.put("responseMimeType", "application/json");
        }
        // Thinking would spend the small output budget; Flash-Lite has it off already
        config.putObject("thinkingConfig").put("thinkingBudget", 0);
        return root.toString();
    }

    static AiReply parse(String body) {
        try {
            JsonNode root = JSON.readTree(body);
            StringBuilder text = new StringBuilder();
            root.path("candidates").path(0).path("content").path("parts")
                    .forEach(part -> text.append(part.path("text").asText("")));
            if (text.isEmpty()) {
                throw new AiUnavailableException("empty answer (" + root.path("candidates").path(0).path("finishReason").asText("none") + ")");
            }
            return new AiReply(text.toString(), root.path("usageMetadata").path("totalTokenCount").asInt(0));
        } catch (IOException e) {
            throw new AiUnavailableException("unreadable answer");
        }
    }
}
