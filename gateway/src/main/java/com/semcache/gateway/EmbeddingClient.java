package com.semcache.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Calls the Python service to turn text into a vector. */
@Component
public class EmbeddingClient {

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String baseUrl;

    public EmbeddingClient(HttpClient http, ObjectMapper mapper,
                           @Value("${semcache.embedding-url}") String baseUrl) {
        this.http = http;
        this.mapper = mapper;
        this.baseUrl = baseUrl;
    }

    public float[] embed(String text) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/embed"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(Map.of("text", text))))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("Embedding service error: " + resp.statusCode());
        }
        JsonNode arr = mapper.readTree(resp.body()).get("embedding");
        float[] vec = new float[arr.size()];
        for (int i = 0; i < vec.length; i++) {
            vec[i] = (float) arr.get(i).asDouble();
        }
        return vec;
    }
}
