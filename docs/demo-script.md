# Demo script (≈ 8 minutes)

Use only synthetic data (`evaluation/dataset/employee_handbook.txt`).

1. **Problem (30 s)** — knowledge is scattered across PDFs and Word files; chatbots invent answers.
2. **Ingest (1 min)** — sign in, *Library* → drop `employee_handbook.txt`. Show the *Queued → Indexing → Ready* status and passage count. Drop it again: the duplicate is rejected.
3. **Ask and cite (2 min)** — "How many days of annual leave do full-time employees get?" Click the yellow **1** chip: the source panel shows the passage with matching words highlighted.
   Ask the follow-up "And how long can unused leave be carried over?" — it works because the question is rewritten using the conversation.
4. **No-answer case (1 min)** — "Does the company offer a pension plan?" → *No supporting evidence*. Explain the three guards: retrieval gate, model rule, citation validation.
5. **Security (1 min)** — sign in as a second user: cannot open the first user's space (404). Share the space as a member: can ask, cannot upload/delete. Mention SQL-level filtering and injection defences.
6. **Evidence (1.5 min)** — *Admin → Evaluation*: run `benchmark.json`, show Recall@K, MRR, refusal metrics and p95 — **only numbers you measured**, with dataset size and limitations.
7. **Trade-off (1 min)** — e.g. why the threshold is configurable, or why hybrid retrieval + RRF; show what the evaluation revealed.
8. **Support (30 s)** — *Help* page: contact form and rahul1404gupta@gmail.com.
