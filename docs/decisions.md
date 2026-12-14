# Decision log

| Date | Decision | Alternatives | Reason | Consequences |
|---|---|---|---|---|
| 2026-10-17 | Modular monolith, one PostgreSQL | Microservices, separate vector DB | Roadmap: no extra infrastructure without a real requirement | Simple ops; split ingestion into a worker later if needed |
| 2026-10-17 | Spring AI for chat + embeddings, Gemini through its OpenAI-compatible endpoint | Vertex AI starter; hand-written REST client | One supported abstraction, key-based auth, provider stays swappable behind `EmbeddingGateway` / `LlmClient` | Property names depend on Spring AI version; verify on upgrade |
| 2026-10-17 | Own JDBC SQL for retrieval instead of Spring AI `VectorStore` | `PgVectorStore` + filter expressions | Access control, hybrid search and ranking must live in one auditable query | More SQL to maintain; no automatic schema management (Flyway owns it) |
| 2026-10-17 | `gemini-embedding-001` at 768 dimensions | 3072 (default) | Smaller index and faster search with little quality loss; matches `vector(768)` | Changing model/dimension = migration + re-index |
| 2026-10-17 | Hybrid retrieval with RRF + heuristic reranker | Cross-encoder / LLM reranker | Transparent, free, no extra latency; calibrated 0–1 score drives the evidence gate | Lower ceiling than a learned reranker; swap behind `Reranker` |
| 2026-10-17 | Refuse answers without valid `[S#]` citations | Show uncited answers | Traceability is the product's point | Occasional false refusals; visible in the evaluation |
| 2026-10-17 | JWT (HS256) in `sessionStorage`, stateless | Cookie sessions | Simple SPA/API split; no CSRF surface | No server-side revocation; XSS must be prevented (React escaping, CSP, no `innerHTML`) |
| 2026-10-17 | In-memory rate limiter | Redis/Bucket4j | Single instance for now | Replace when scaling horizontally |
| 2026-10-17 | Streaming, OCR, Redis worker postponed | Implement now | Roadmap schedule note: finish the reliable core first | Added later without contract changes |
| 2026-10-17 | `offline` AI provider | Mock server | Runs demos/CI without keys or network | Extractive answers, lexical embeddings: not representative of production quality |
| 2026-10-18 | Overview mode for broad requests (summaries, key points) | Lower the relevance threshold globally | Broad questions share no specific words with any passage, so they can never pass a relevance gate; sampling opening passages per document keeps the gate strict for specific questions | Summaries cover only the first passages of each document (up to 8 passages) |
| 2026-10-18 | `LLM_BASE_URL` configurable; admin System check + start-up self-check | Fixed Gemini URL | Wrong key type or model name was previously invisible; the check names the failing dependency and a fix | Check makes two tiny model calls per run |
