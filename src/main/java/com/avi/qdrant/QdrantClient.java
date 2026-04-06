package com.avi.qdrant;


import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class QdrantClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;

    public QdrantClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public JsonNode createCollection(String name, int vectorSize) throws IOException, InterruptedException {
        String body = """
        {
          "vectors": { "size": %d, "distance": "Cosine" }
        }
        """.formatted(vectorSize);

        return putJson("/collections/" + name, body);
    }

    public JsonNode upsert(String collection, String bodyJson) throws IOException, InterruptedException {
        return putJson("/collections/" + collection + "/points?wait=true", bodyJson);
    }

    public JsonNode search(String collection, String bodyJson) throws IOException, InterruptedException {
        return postJson("/collections/" + collection + "/points/search", bodyJson);
    }

    private JsonNode putJson(String path, String body) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2) {
            throw new RuntimeException("Qdrant PUT failed: HTTP " + resp.statusCode() + "\n" + resp.body());
        }
        return MAPPER.readTree(resp.body());
    }

    private JsonNode postJson(String path, String body) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2) {
            throw new RuntimeException("Qdrant POST failed: HTTP " + resp.statusCode() + "\n" + resp.body());
        }
        return MAPPER.readTree(resp.body());
    }
}
