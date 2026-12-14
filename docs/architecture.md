# Architecture

```mermaid
flowchart LR
  UI[React + TypeScript] -->|/api/v1 JSON, JWT| API[Spring Boot REST API]
  API --> SVC[Application services]
  SVC --> ING[Ingestion pipeline]
  SVC --> RAG[Retrieval + answer pipeline]
  ING --> DB[(PostgreSQL + pgvector)]
  RAG --> DB
  ING -->|embeddings| LLM[Gemini via Spring AI]
  RAG -->|embeddings, chat| LLM
```

## Modules (`com.knowsphere.*`)
| Package | Responsibility |
|---|---|
| `api` | Controllers and DTO contracts; no business logic |
| `security` | JWT, filter chain, `AccessService` (membership/ownership), admin bootstrap |
| `document` | Upload, list, delete, re-index; knowledge spaces and sharing |
| `ingestion` | File validation, storage, parsers (PDF/DOCX/TXT), chunker, pipeline, background worker, recovery |
| `rag` | Embedding and LLM gateways (Spring AI / offline), hybrid retrieval, reranker, evidence policy, prompts, citation parsing, answer service |
| `conversation` | Chat orchestration and persisted history |
| `persistence` | JDBC repositories (all SQL, including access-filtered vector search) |
| `evaluation`, `support` | Benchmark runner; support messages and e-mail |
| `common`, `config` | Errors, request ids, rate limiting, text utilities, typed settings |

## Flow A — ingestion
1. `POST /documents`: owner check → rate limit → size/extension/**content** validation → SHA-256 → file stored under a random key → row `PENDING`
   (unique `(space_id, content_hash)` rejects duplicates, even under races).
2. After commit, an event hands the id to a bounded worker pool. `claimForProcessing` (atomic `PENDING→PROCESSING`) makes processing single-run.
3. Parse (page numbers for PDF, headings as sections for DOCX) → chunk (paragraph/sentence aware, overlap, never across pages, deterministic ids, in-document duplicates dropped)
   → embed in batches (dimension verified) → `replaceChunks` (delete + insert in one transaction = idempotent) → `COMPLETED`, or `FAILED` with a safe message.
4. Recovery: restart re-queues interrupted work; a sweeper re-queues stale `PENDING` and fails stuck `PROCESSING`.

## Flow B — question answering
1. Validate and rate-limit; require space membership; load history for follow-ups.
2. Rewrite follow-ups into a standalone query (LLM; falls back to concatenation).
3. Embed the query; run vector search and keyword (OR tsquery) search — **both filtered by membership in SQL**; fuse with RRF; rerank
   (`0.5·similarity + 0.4·term coverage + 0.1·phrase`).
4. **Evidence gate:** best relevance below `RAG_MIN_RELEVANCE` → refuse without calling the LLM.
5. Prompt: rules + numbered, defanged sources. Answer must carry `[S#]` markers; markers are validated against the supplied sources, unknown ones stripped,
   zero valid markers → refusal; output containing the hidden canary is blocked.
6. Persist question + answer (+ citations, token usage, latency) atomically; the UI renders clickable citation chips and a source panel that fetches the passage (access-checked).

## Data model
`app_user`, `knowledge_space`, `space_member`, `document`, `chunk(embedding vector(768))`, `conversation`, `message`, `support_message`, `eval_run`.
Indexes: HNSW (cosine) on embeddings, GIN full-text, unique `(space_id, content_hash)`, unique `(document_id, chunk_index|content_hash)`.
Changing the embedding model/dimension requires a migration and re-indexing all documents (the `embedding_model` is recorded per document).

## Resilience
Bounded timeouts and retries (3 attempts, exponential backoff, 429 only) for model calls; bounded queues; graceful shutdown; start-up validation of secrets and dimensions;
health endpoint reports only `UP/DOWN`; the UI polls document status with back-off only while something is processing.
