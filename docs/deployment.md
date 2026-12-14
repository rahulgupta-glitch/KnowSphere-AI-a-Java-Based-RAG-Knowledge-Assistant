# Deployment guide

## 0. Before anything else: secrets
* `.env` is **never** committed (it is in `.gitignore`) and `.env.example` contains **placeholders only**.
* If a real key or password was ever committed, pushed, pasted into a chat or shared in a zip, **treat it as leaked**: create a new Gemini key, change the database and admin passwords, generate a new `JWT_SECRET`.
  Removing it from the file is not enough; it stays in git history.
* Use long, unique values: `openssl rand -base64 24` for `DB_PASSWORD` and `ADMIN_PASSWORD`, `openssl rand -base64 48` for `JWT_SECRET`.
* Use a Google **AI Studio** API key (starts with `AIza`) from aistudio.google.com/apikey. Keys starting with `AQ.` are Vertex AI keys and are rejected by the default endpoint.

## 1. Check the stack locally first
```bash
docker compose up --build -d
java scripts/SmokeTest.java http://localhost:8080 <adminEmail> <adminPassword>     # from the repository root
```
Open **Admin → System check**. All four lines (Database, pgvector, Embedding model, Chat model) must be OK before you deploy.

## 2. Server requirements
A Linux VM with 2 vCPU, 4 GB RAM, 20 GB disk, Docker Engine + Compose v2. Ports **80 and 443** open to the internet; everything else closed.
The database and backend are never published: only the web container (and Caddy in production) is reachable.

## 3. Deploy with automatic HTTPS
1. Point a DNS `A` record for your domain at the server.
2. Copy the project to the server, then `cp .env.example .env` and fill it in. Additionally set
   ```
   DOMAIN=assistant.example.com
   ACME_EMAIL=you@example.com
   APP_BIND=127.0.0.1
   CORS_ORIGINS=https://assistant.example.com
   ```
3. Start:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
   ```
   Caddy obtains and renews the TLS certificate automatically.
4. Verify: `https://assistant.example.com/api/v1/health` returns `{"status":"UP"}`; run the smoke test against the https URL; open **Admin → System check**.

## 4. Operations
| Task | Command |
|---|---|
| Status | `docker compose ps` |
| Logs | `docker compose logs backend --tail=100` (look for `Self-check FAILED`) |
| Update | `git pull && docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build` (Flyway migrates automatically) |
| Backup (daily, via cron/Task Scheduler) | `scripts/backup.sh` or `scripts/backup.ps1` |
| Restore | `scripts/restore.sh backups/knowsphere-<time>.dump` |
| Stop | `docker compose down` (data survives; `down -v` deletes it) |

Keep backups **off the server** too, and test a restore once.

## 5. Production checklist
- [ ] Secrets rotated and unique; `.env` not in git; `.env.example` has placeholders only
- [ ] `AI_PROVIDER=gemini`; System check all green; model names confirmed
- [ ] HTTPS working; HTTP redirects to HTTPS; `APP_BIND=127.0.0.1`
- [ ] Firewall: only 22 (restricted), 80, 443
- [ ] `ADMIN_PASSWORD` is strong; no other admin accounts exist
- [ ] Backups scheduled and a restore tested
- [ ] `RAG_MIN_RELEVANCE` tuned with the evaluation page on your real documents
- [ ] SMTP configured if you want support messages e-mailed (`MAIL_ENABLED=true`); otherwise read them in Admin → Support inbox
- [ ] Gemini quota/billing set to expected volume; per-user rate limits reviewed (`application.yml`)

## 6. Known limits to plan for
* Single instance: the rate limiter and document worker are in-memory/local. To scale out, move rate limiting to Redis and the worker to a separate service.
* Stateless JWTs (8 h) cannot be revoked before they expire.
* Scanned PDFs need OCR (not implemented). Embedding-model changes require re-indexing all documents.
