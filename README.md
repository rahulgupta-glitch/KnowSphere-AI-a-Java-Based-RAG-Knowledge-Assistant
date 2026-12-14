# KnowSphere AI — Enterprise RAG Knowledge Assistant

> Turn scattered organisational documents into a searchable, **verifiable** knowledge system powered by AI.

Upload PDF / Word / text files → ask questions in natural language → get answers that **cite the exact document and page**,
or an honest *"not enough evidence"* when the documents don't say.

**Stack (Java-first, as specified in the roadmap):** Java 21 · Spring Boot 3.4 · Spring AI 1.0 · Google Gemini API ·
PostgreSQL + pgvector · Apache PDFBox / POI · Spring Security (JWT) · Flyway · React + TypeScript + Vite · Docker Compose · GitHub Actions.
Shape: a **modular monolith** — no microservices, one database.

## Features
| Priority | Feature | Where |
|---|---|---|
| P0 | Ingestion: upload → validate → parse → chunk → embed → index, with status | `ingestion/`, Library page |
| P0 | RAG Q&A with **citations** (document, page/section, clickable source passage) | `rag/`, Ask page |
| P0 | **Insufficient-evidence fallback** (retrieval gate + model rule + citation validation) | `EvidencePolicy`, `DefaultAnswerService` |
| P0 | Document management: list, delete, re-index | Library page |
| P1 | Persisted conversations and follow-up questions (query rewriting) | `conversation/`, `QueryRewriter` |
| P1 | Hybrid retrieval (pgvector + full-text) fused with RRF, then reranked | `HybridRetrievalService` |
| P1 | Authentication + knowledge-space authorisation enforced **in the SQL** | `security/`, `ChunkRepository` |
| P1 | Evaluation dashboard: Recall@K, MRR, Precision@K, refusal metrics, p50/p95 latency | Admin page |
| P2 | Background ingestion with job status, crash recovery | `IngestionListener`, `IngestionRecovery` |
| — | **Overview mode**: "summarise this", "what is this about", "key points" are answered from a spread of passages with citations | `OverviewIntent`, `ChatService` |
| — | **Ask all documents or just one**: a "Search in" selector on the Ask page limits a question to a single document; citations always name the source file and page | `ChatService`, `ChunkRepository` |
| — | **System check** (Admin): live test of database, pgvector, embedding and chat models with actionable hints; also logged at start-up | `ProviderDiagnostics` |
| — | Contact the administrator / support: **rahul1404gupta@gmail.com** (Help page, footer, sign-in screen) | `support/`, Help page |

Deliberately **not** included yet (the roadmap says to postpone them): token streaming, OCR for scanned PDFs, Redis/worker split.

## Quick start (Docker)
```bash
cp .env.example .env
#   edit .env: set DB_PASSWORD, JWT_SECRET (openssl rand -base64 48), LLM_API_KEY (Google AI Studio key)
#   optional: ADMIN_EMAIL / ADMIN_PASSWORD to create the administrator (needed for the Admin page)
docker compose up --build
```
Open **http://localhost:8080**. Health check: `GET http://localhost:8080/api/v1/health`.

Then sign in as the administrator, open **Admin → System check** and confirm every line is OK. Use a Google **AI Studio** key (`AIza…`); Vertex AI keys (`AQ.…`) are rejected by the default endpoint.

### Verify everything end to end (admin + normal user + sample PDF)
```bash
java scripts/SmokeTest.java http://localhost:8080 <adminEmail> <adminPassword>     # JDK 17+, run from the repository root
```
It registers a throw-away user, uploads `evaluation/dataset/sample_policy.pdf`, checks page-number citations, refusals, summaries, follow-ups, isolation between users, sharing roles, evaluation, re-index, delete and the support form, then prints PASS/FAIL per check. A `sample_onboarding.docx` is included for testing Word headings.

**Deploying?** Free options without buying a domain: [docs/free-deployment.md](docs/free-deployment.md). Production with your own domain: [docs/deployment.md](docs/deployment.md).

**Free-tier note:** Gemini's free tier allows only about 20 requests per day per model. Set `LLM_FALLBACK_MODELS` in `.env` to use several models, keep `REWRITE_WITH_LLM=false`, or enable billing for real use.

*No API key?* Set `AI_PROVIDER=offline` and `RAG_MIN_RELEVANCE=0.22` in `.env`. This uses deterministic local embeddings and an
extractive answerer — good for trying the product, running CI and demos, **not** representative of Gemini answer quality.

## Local development (without Docker for the app)
```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d db      # PostgreSQL + pgvector on 127.0.0.1:5432
cd backend && SPRING_PROFILES_ACTIVE=local DB_PASSWORD=<same as .env> LLM_API_KEY=<key> mvn spring-boot:run
cd frontend && npm install && npm run dev                                    # http://localhost:5173 (proxies /api)
```
Maven wrapper: `backend/mvnw` is a minimal downloader. To use the official one run once `mvn -N wrapper:wrapper -Dmaven=3.9.9`.

## Tests
`pom.xml` lives in the **`backend`** folder, so Maven commands must run there (not in the project root). If `mvn` is "not recognized", Maven is not installed on your PC. You do not need to install it:

```powershell
# Unit tests, no Maven install needed (uses Docker; first run downloads dependencies, a few minutes)
docker run --rm -v "${PWD}\backend:/build" -w /build maven:3.9-eclipse-temurin-21 mvn -B test
```
For the full suite including the Testcontainers integration tests, either install Maven (maven.apache.org/download, add its `bin` folder to PATH, then `cd backend; mvn verify` with Docker Desktop running), or push the project to a private GitHub repository: `.github/workflows/ci.yml` runs `mvn -B verify` for you on every push (Actions tab).

```bash
cd frontend && npm install && npm test && npm run typecheck      # needs Node 20
```
Integration tests cover: upload → index → ask → cite, refusal, follow-ups, duplicate rejection, fake file content,
cross-user isolation, sharing roles, re-index idempotency, delete, auth, admin-only routes, support messages, and the evaluation endpoint.

## Security highlights
* **Authorisation in the database query**: every vector/keyword search joins `space_member`; unauthorised chunks are never read, let alone sent to the LLM.
* Non-members get `404` (not `403`) so the existence of other users' data is not revealed. Login errors and registration conflicts are deliberately vague; login timing is equalised.
* JWT (HS256, 8 h) with a mandatory strong secret; BCrypt passwords; rate limits on login, upload, chat and support; admins are created only from environment variables.
* Uploads validated by extension **and** content (magic bytes / zip structure / UTF-8), stored under server-generated names, size-limited.
* **Prompt-injection defences**: document text is defanged and wrapped as untrusted data, the model is told never to follow it, answers without valid `[S#]` citations are rejected, invented citations are stripped, and a hidden canary blocks system-prompt leaks.
* Errors are mapped to a single safe shape with a request id; stack traces, SQL, paths and hashes never reach clients. DTOs expose no internal ids or storage keys. API docs are off by default. Backend and database are not published by Compose; nginx adds CSP, `nosniff`, frame and referrer headers.
* Secrets only via environment variables; `.env` is git-ignored; placeholder secrets are refused at start-up.

## Repository layout
```
backend/    Spring Boot (api, config, document, ingestion, rag, conversation, security, persistence, support, evaluation, common)
frontend/   React + TypeScript (typed API client, lazy-loaded pages)
evaluation/ sample handbook, labelled benchmark, report template
docs/       architecture, API contracts, demo script, decision log
```

## Verification status — what was and was not run
* **Compiled against the real libraries:** the whole backend (main and test sources, including the PDFBox/POI parser tests and the Testcontainers integration suite) was compiled by the maintainer's VS Code Java build. The `target/` output contains classes for all 99 source files.
* **Observed running:** `docker compose up --build` starts all three containers healthy; Flyway applies the schema to PostgreSQL 16 + pgvector; the administrator account is created; the UI loads and the Ask, Library and Admin pages render.
* **Executed in the build sandbox:** 45 backend unit tests and 7 frontend logic tests (against the real classes with minimal stubs); the sample PDF's pages run through the real chunker, embeddings and reranker (correct page found for each question); `scripts/SmokeTest.java` validated against a stand-in server.
* **Still to run on your machine:** `mvn verify` (Docker required), `scripts/SmokeTest.java` against the live stack, and anything involving **real Gemini calls**. Real answer quality, latency and cost have **not** been measured.

## How multiple documents are searched
Every question is answered from **one knowledge space** (chosen at the top right). By default all completed documents in that space are searched together and each citation shows its file name and page. To ask about a single file, pick it in the **Search in** selector above the question box (it appears when the space has two or more documents). To keep topics completely separate, put them in different knowledge spaces (Library → New knowledge space).

## Troubleshooting: "The AI service … unavailable"
The message now says what kind of problem it is (usage limit, busy, credentials, model not available). Check **Admin → System check**, then `docker compose logs backend --tail=100` and look for `LLM provider call failed` or `Embedding provider call failed`: the line after it holds the provider's HTTP status. Rate limits and temporary overloads are retried automatically (up to 3 attempts); if it persists, wait a minute or check your Gemini quota.

## Known limitations
Scanned PDFs need OCR (not implemented); DOCX has sections but no page numbers; the rate limiter is in-memory (single instance);
JWTs are stateless (no server-side revocation before expiry); HNSW + filtered search can return fewer than K rows in very large multi-space deployments (tune `hnsw.ef_search`/enable iterative scans).
