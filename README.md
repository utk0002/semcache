# SemCache

A semantic caching gateway for LLM apps. When a user asks a question that *means* the same
as one already answered, the gateway returns the saved answer instantly instead of paying for
another LLM call.

**Stack:** Java 17, Spring Boot, Python (FastAPI), Redis Stack (vector search), Docker, JUnit

## How it works

```
Client -> Spring Boot gateway -> Python embedding service (text -> 384 numbers)
              |
              +-> Redis vector search (filtered to THIS user's entries)
                    HIT  -> replay saved answer as an SSE stream
                    MISS -> call the LLM, stream the answer to the client,
                            save it in Redis with a TTL
```

- **Per-user namespaces:** every cache entry carries a `user_id` tag and every search is filtered by it, so one user can never receive another user's cached answer.
- **TTL eviction:** each entry is written with an expiry; Redis deletes it automatically.
- **SSE streaming:** both cache hits and misses are delivered as Server-Sent Events.
- **OpenAI-style API:** `POST /v1/chat/completions` with `{"model", "messages"}`.

## Run it

```bash
docker compose up --build
```

Runs with a mock LLM by default (no API key needed). For a real model:

```bash
LLM_MODE=openai OPENAI_API_KEY=sk-... docker compose up --build
```

## Try it

```bash
curl -N -i http://localhost:8080/v1/chat/completions \
  -H "Content-Type: application/json" -H "X-User-Id: alice" \
  -d '{"model":"mock","messages":[{"role":"user","content":"How do I reset my password?"}]}'
```
Look for `X-Cache: MISS`. Now ask `"I forgot my password, what should I do?"` -> `X-Cache: HIT`.

Stats: `curl http://localhost:8080/stats`


## Tests and Benchmark

Run these commands from the project root:

```bash
mvn -f gateway/pom.xml test
python -m pip install -r benchmark/requirements.txt
python benchmark/run_benchmark.py
```

Make sure the Docker services are running before executing the benchmark.


## Benchmark Results

| Metric | Result |
|---|---:|
| Paraphrase hit rate | **85% (17/20)** |
| False hits (unrelated prompts) | **0/5** |
| Cross-user leaks | **0/10** |
| Average MISS latency | 1.59s |
| Average HIT latency | 0.34s |
| Overall cache hit rate | **37.8% (17/45)** |
| LLM calls avoided | 17 |



## Configuration

| Env var | Default | Meaning |
|---|---|---|
| `CACHE_TTL_SECONDS` | 3600 | How long a saved answer lives |
| `CACHE_MAX_DISTANCE` | 0.25 | Max cosine distance for a hit (lower = stricter) |
| `LLM_MODE` | mock | `mock` or `openai` |

## Limitations / next steps

- User id is taken from a header for demo purposes; production should use verified auth (JWT/API key).
- Tests cover utility logic; Redis integration tests (Testcontainers) are a natural next step.
