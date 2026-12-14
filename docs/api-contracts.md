# API contracts (v1)

All endpoints are under `/api/v1`, JSON, `Authorization: Bearer <jwt>` unless marked public. Errors use one shape:
```json
{ "code": "validation_failed", "message": "Some fields are invalid.", "requestId": "…", "fieldErrors": { "email": "must be a well-formed email address" } }
```
Resources the caller may not access return `404`. Rate limit: `429 rate_limited`.

| Method & path | Purpose | Notes |
|---|---|---|
| `POST /auth/register` · `POST /auth/login` (public) | Create account / sign in → `{token, expiresInSeconds, user}` | password ≥ 10 chars, letters + digits |
| `GET /auth/me` | Current profile | |
| `GET /spaces` · `POST /spaces` | List / create knowledge spaces | role `OWNER` or `MEMBER` |
| `GET/POST /spaces/{id}/members` · `DELETE /spaces/{id}/members/{userId}` | Owner-only sharing | `POST` always returns `202` (no account enumeration) |
| `POST /documents` (multipart `spaceId`, `file`) | Upload PDF/DOCX/TXT | `202` + document; `409 duplicate_document`; `400 invalid_file_content` |
| `GET /documents?spaceId=` · `GET /documents/{id}` | List / status | `status`: `PENDING PROCESSING COMPLETED FAILED` |
| `POST /documents/{id}/reindex` · `DELETE /documents/{id}` | Owner-only | delete cascades to chunks and vectors |
| `GET /chunks/{id}` | Source passage behind a citation | members only |
| `POST /chat` | Ask a question | see below |
| `GET /conversations` · `GET /conversations/{id}` · `DELETE /conversations/{id}` | History (private to the user) | |
| `POST /support/contact` (public) | Message to the administrator | always stored; e-mailed if SMTP enabled |
| `POST /evaluation/run` · `GET /evaluation/runs` · `GET /support/messages` · `GET /admin/diagnostics` | **Admin only** | diagnostics: live DB, pgvector, embedding and chat checks with hints; never returns keys |
| `GET /health` (public) | `{"status":"UP"}` / `503 {"status":"DOWN"}` | no details |

### `POST /chat`
Request: `{ "spaceId": "uuid", "conversationId": "uuid|null", "documentId": "uuid|null", "question": "…" }` (question ≤ 2000 chars after trimming). `documentId` is optional: when set, only that document (which must belong to `spaceId`) is searched; when omitted, all documents in the space are searched.
```json
{
  "conversationId": "…", "messageId": "…", "status": "answered", "latencyMs": 1420,
  "answer": "Full-time employees receive 25 days of paid annual leave [S1].",
  "citations": [
    { "label": "S1", "documentId": "…", "documentName": "employee_handbook.txt", "page": null,
      "section": "Annual leave", "chunkId": "…", "snippet": "Full-time employees receive 25 days …" }
  ]
}
```
`status` is `answered` or `insufficient_evidence` (then `citations` is empty). `502 upstream_unavailable` when the AI provider fails.
Citation `label`s match the `[S#]` markers in `answer`; only sources actually supplied to the model can appear.
