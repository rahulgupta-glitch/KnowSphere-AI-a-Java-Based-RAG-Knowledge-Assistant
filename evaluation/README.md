# Evaluation

`dataset/employee_handbook.txt` is a **synthetic, non-sensitive** sample document and `dataset/benchmark.json` holds
labelled questions for it (13 answerable, 5 unanswerable). Extend it to 50–100 questions that cover:
single-passage, multi-passage, follow-up, unanswerable, and conflicting/outdated information.

## How to run
1. Sign in as the administrator (`ADMIN_EMAIL` / `ADMIN_PASSWORD`), open **Library**, upload `employee_handbook.txt` to a space.
2. Open **Admin → Evaluation**, paste the contents of `benchmark.json`, choose the space and K, run.
3. Copy the numbers into `reports/` (use `reports/REPORT_TEMPLATE.md`). Runs are also stored in the database.

## What is measured
| Metric | Meaning |
|---|---|
| Recall@K | Share of answerable questions with at least one relevant passage in the top K |
| MRR | Mean reciprocal rank of the first relevant passage |
| Precision@K | Share of the top K that is relevant |
| False refusal rate | Answerable questions the evidence gate declined |
| No-answer accuracy | Unanswerable questions correctly declined |
| Citation correctness | (with "generate answers") answers whose citations point at relevant passages |
| Latency p50 / p95 | Nearest-rank percentiles, single-user load |

A passage is *relevant* when it comes from `expectedDocument` (if set) and contains at least one of `expectedKeywords`.

## Limits — read before quoting numbers
* Faithfulness (are all claims supported?) is **not** computed automatically; sample answers by hand.
* Keyword-based relevance can under- or over-count; keep the dataset reviewed by a human.
* The relevance threshold (`RAG_MIN_RELEVANCE`) trades false refusals against wrong answers: tune it using the
  false-refusal rate and no-answer accuracy together, changing one setting at a time.
* Report dataset size, embedding model, chunk settings, hardware and load alongside every number. Never publish numbers you did not measure.
