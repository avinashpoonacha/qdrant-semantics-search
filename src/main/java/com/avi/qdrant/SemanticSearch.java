package com.avi.qdrant;

import com.avi.qdrant.common.Credentials;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

public class SemanticSearch {

        private static final ObjectMapper MAPPER = new ObjectMapper();
        private static final HttpClient HTTP = HttpClient.newHttpClient();
        private static final String EMBEDDING_MODEL = "text-embedding-3-small";
    private static final ObjectMapper YAML_MAPPER = YAMLMapper.builder().build();
        private static final String QDRANT_URL = "http://localhost:6333";
        private static final String COLLECTION = "kb_demo";

        public static void main(String[] args) throws Exception {
            Credentials creds = loadCredentialsFromClasspath();

            // prefer credentials.yml value, otherwise fall back to environment
            String apiKey = null;
            if (creds != null && creds.getOpenai() != null && creds.getOpenai().getApiKey() != null) {
                apiKey = creds.getOpenai().getApiKey();
            }

            if (apiKey == null || apiKey.isBlank()) {
                Map<String, String> env = System.getenv();
                if (env.containsKey("OPENAI_API_KEY")) {
                    apiKey = env.get("OPENAI_API_KEY");
                }
            }

            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("Missing OpenAI API key. Set it in `src/main/resources/credentials.yml` or via the OPENAI_API_KEY environment variable.");
            }

            List<Item> items = sampleItems();

            // 1) Embed one item to learn vector length (dimension)
            float[] v0 = embed(apiKey, items.get(0).text());
            int dim = v0.length;

            QdrantClient qdrant = new QdrantClient(QDRANT_URL);

            // 2) Create collection (safe to run multiple times; if it exists, you may see an error)
            try {
                qdrant.createCollection(COLLECTION, dim);
                System.out.println("Created collection: " + COLLECTION + " (dim=" + dim + ")");
            } catch (RuntimeException e) {
                System.out.println("Collection may already exist. Continuing...");
            }

            // 3) Upsert points
            System.out.println("Embedding + upserting " + items.size() + " items...");
            String upsertBody = buildUpsertBody(apiKey, items);
            qdrant.upsert(COLLECTION, upsertBody);
            System.out.println("Done.\n");

            // 4) Interactive search
            try (Scanner sc = new Scanner(System.in)) {
                while (true) {
                    System.out.print("Query (or 'exit'): ");
                    String q = sc.nextLine();
                    if (q == null || q.isBlank()) continue;
                    if (q.equalsIgnoreCase("exit")) break;

                    System.out.print("Optional category filter (ACCOUNT/INCIDENT/DEPLOYMENT/DB/ACCESS/CONCEPTS or blank): ");
                    String cat = sc.nextLine().trim();

                    float[] qVec = embed(apiKey, q);

                    String searchBody = buildSearchBody(qVec, cat.isBlank() ? null : cat, 5);
                    JsonNode resp = qdrant.search(COLLECTION, searchBody);

                    System.out.println("\nTop matches:");
                    JsonNode resultArr = resp.path("result");
                    for (int i = 0; i < resultArr.size(); i++) {
                        JsonNode r = resultArr.get(i);
                        double score = r.path("score").asDouble();
                        JsonNode payload = r.path("payload");
                        String text = payload.path("text").asText();
                        String category = payload.path("category").asText();
                        System.out.printf(Locale.US, "  #%d score=%.4f [%s] %s%n", i + 1, score, category, text);
                    }
                    System.out.println();
                }
            }
        }

        // ---------------- Embeddings ----------------

        private static float[] embed(String apiKey, String input) throws IOException, InterruptedException {
            String body = """
                {
                  "model": "%s",
                  "input": %s
                }
                """.formatted(EMBEDDING_MODEL, MAPPER.writeValueAsString(input));

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/embeddings"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() / 100 != 2) {
                throw new RuntimeException("Embedding call failed: HTTP " + resp.statusCode() + "\n" + resp.body());
            }

            JsonNode root = MAPPER.readTree(resp.body());
            JsonNode arr = root.path("data").get(0).path("embedding");
            float[] v = new float[arr.size()];
            for (int i = 0; i < arr.size(); i++) v[i] = (float) arr.get(i).asDouble();
            return v;
        }

        // ---------------- Qdrant body builders ----------------

        private static String buildUpsertBody(String apiKey, List<Item> items) throws IOException, InterruptedException {
            // Build JSON:
            // { "points": [ { "id": 1, "vector": [...], "payload": {"text":"...", "category":"ACCOUNT"} }, ... ] }
            var points = new ArrayList<Map<String, Object>>();

            for (int i = 0; i < items.size(); i++) {
                Item item = items.get(i);
                float[] vec = embed(apiKey, item.text());

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("text", item.text());
                payload.put("category", item.category().name());

                Map<String, Object> p = new LinkedHashMap<>();
                p.put("id", i + 1);
                p.put("vector", vec);
                p.put("payload", payload);

                points.add(p);
            }

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("points", points);
            return MAPPER.writeValueAsString(body);
        }

        private static String buildSearchBody(float[] queryVector, String categoryOrNull, int limit) throws IOException {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("vector", queryVector);
            body.put("limit", limit);

            if (categoryOrNull != null) {
                // Qdrant filter:
                // { "filter": { "must": [ { "key": "category", "match": { "value": "ACCOUNT" } } ] } }
                Map<String, Object> match = Map.of("value", categoryOrNull);
                Map<String, Object> cond = Map.of("key", "category", "match", match);
                Map<String, Object> filter = Map.of("must", List.of(cond));
                body.put("filter", filter);
            }

            // helpful: return payload so we can print text/category
            body.put("with_payload", true);
            body.put("with_vector", false);

            return MAPPER.writeValueAsString(body);
        }

        // ---------------- Sample data ----------------

        private enum Category { ACCOUNT, INCIDENT, DEPLOYMENT, DB, ACCESS, CONCEPTS }
        private record Item(String text, Category category) {}

        private static List<Item> sampleItems() {
            return List.of(
                    new Item("How do I reset my password?", Category.ACCOUNT),
                    new Item("I can't log in to my account.", Category.ACCOUNT),
                    new Item("How to unlock my account after too many attempts.", Category.ACCOUNT),
                    new Item("How do I set up multi-factor authentication?", Category.ACCOUNT),

                    new Item("Steps to rotate database credentials in production.", Category.DB),
                    new Item("How to troubleshoot Oracle deadlocks.", Category.DB),
                    new Item("How to validate DB migrations in CI.", Category.DB),

                    new Item("Runbook: restart the payment service safely.", Category.INCIDENT),
                    new Item("Troubleshooting: high latency in the orders API.", Category.INCIDENT),
                    new Item("What should I do if the system is down?", Category.INCIDENT),

                    new Item("Procedure to roll back a failed deployment.", Category.DEPLOYMENT),
                    new Item("Instructions for blue/green deployment.", Category.DEPLOYMENT),

                    new Item("How to request access to the reporting dashboard.", Category.ACCESS),
                    new Item("Where do I find the service ownership information?", Category.ACCESS),

                    new Item("What is RTO and how is it measured?", Category.CONCEPTS),
                    new Item("What is the difference between unit and integration tests?", Category.CONCEPTS)
            );
        }
    private static Credentials loadCredentialsFromClasspath() throws IOException {
        try (InputStream in = SemanticSearch.class.getResourceAsStream("/credentials.yml")) {
            if (in == null) return null;
            return YAML_MAPPER.readValue(in, Credentials.class);
        }
    }
    }