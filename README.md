# Qdrant Semantic Search

A Java demo that embeds a small knowledge base using the **OpenAI Embeddings API** (`text-embedding-3-small`), stores the vectors in a local **Qdrant** instance, and lets you run a natural-language semantic search query against them.

---

## Prerequisites

| Requirement | Version / Notes |
|---|---|
| Java | 21+ |
| Maven | 3.9+ |
| Qdrant | Running locally on `localhost:6333` ([Docker quickstart](https://qdrant.tech/documentation/quick-start/)) |
| OpenAI account | API key with access to embedding models |

---

## Configure Credentials

Copy the template and fill in your key:

```yaml
# src/main/resources/credentials.yml
openai:
  api_key: "sk-..."

qdrant:
  host: "localhost"
  port: 6333
```

> `credentials.yml` is listed in `.gitignore` and will never be committed.

Alternatively, export the key as an environment variable:

```zsh
export OPENAI_API_KEY="sk-..."
```

---

## Build & Run

```zsh
# Start Qdrant (Docker)
docker run -p 6333:6333 qdrant/qdrant

# Build
mvn compile

# Run
mvn exec:java
```

---

## Project Structure

```
src/
└── main/
    ├── java/com/avi/qdrant/
    │   ├── SemanticSearch.java   # Entry point – embeds, indexes, and searches
    │   ├── QdrantClient.java     # Thin HTTP wrapper around the Qdrant REST API
    │   └── common/
    │       └── Credentials.java  # YAML-backed credentials POJO
    └── resources/
        └── credentials.yml       # API keys (git-ignored)
```

---

## How It Works

1. A small set of sample items (text + category) is embedded via the OpenAI API.
2. The resulting vectors are upserted into a Qdrant collection (`kb_demo`).
3. A hardcoded query string is embedded and used to search the collection.
4. The top-5 nearest neighbours are printed to stdout.

---

## Roadmap

- [ ] Accept query from stdin / CLI argument
- [ ] Support filtered search by category
- [ ] Add payload storage & retrieval
- [ ] Swap HTTP client for the official Qdrant Java gRPC client
