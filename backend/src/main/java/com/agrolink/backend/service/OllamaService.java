package com.agrolink.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Thin wrapper around the Ollama /api/chat endpoint.
 * Falls back gracefully when Ollama is unavailable.
 */
@Service
public class OllamaService {

    @Value("${ollama.base-url:http://localhost:11434}")
    private String baseUrl;

    @Value("${ollama.model:llama3.2:3b}")
    private String model;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Returns the LLM reply, or null if Ollama is unreachable.
     */
    public String chat(List<Map<String, String>> messages) {
        try {
            String body = mapper.writeValueAsString(Map.of(
                    "model", model,
                    "stream", false,
                    "messages", messages
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/chat"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .timeout(Duration.ofSeconds(60))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                @SuppressWarnings("unchecked")
                Map<String, Object> parsed = mapper.readValue(res.body(), Map.class);
                @SuppressWarnings("unchecked")
                Map<String, Object> message = (Map<String, Object>) parsed.get("message");
                return (String) message.get("content");
            }
        } catch (Exception ignored) {
            // Ollama not reachable — caller will use fallback
        }
        return null;
    }

    public boolean isAvailable() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/tags"))
                    .GET()
                    .timeout(Duration.ofSeconds(3))
                    .build();
            return http.send(req, HttpResponse.BodyHandlers.ofString()).statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }
}
