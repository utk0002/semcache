package com.semcache.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Real LLM (OpenAI-compatible API). Enabled with LLM_MODE=openai. */
@Component
@ConditionalOnProperty(name = "semcache.llm.mode", havingValue = "openai")
public class OpenAiLlmClient implements LlmClient {

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String baseUrl;

    public OpenAiLlmClient(HttpClient http, ObjectMapper mapper,
                           @Value("${semcache.llm.openai-api-key}") String apiKey,
                           @Value("${semcache.llm.openai-base-url}") String baseUrl) {
        this.http = http;
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
    }

    @Override
    public void stream(String model, List<Message> messages, Consumer<String> onChunk) throws Exception {
        String body = mapper.writeValueAsString(Map.of("model", model, "stream", true, "messages", messages));
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<Stream<String>> resp = http.send(req, HttpResponse.BodyHandlers.ofLines());
        try (Stream<String> lines = resp.body()) {
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("LLM error " + resp.statusCode() + ": "
                        + String.join(" ", lines.limit(5).toList()));
            }
            Iterator<String> it = lines.iterator();
            while (it.hasNext()) {
                String line = it.next();
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if (data.equals("[DONE]")) {
                    break;
                }
                JsonNode content = mapper.readTree(data).path("choices").path(0).path("delta").path("content");
                if (!content.isMissingNode() && !content.isNull()) {
                    onChunk.accept(content.asText());
                }
            }
        }
    }
}
