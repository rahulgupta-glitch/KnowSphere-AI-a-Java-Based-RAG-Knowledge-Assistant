import { useCallback, useEffect, useState } from 'react';
import { useSession } from '../auth/SessionContext';
import { useToast } from '../components/Toasts';
import { formatDate, percent } from '../lib/format';
import { api, ApiError } from '../services/api';
import type { Diagnostics, EvalMetrics, EvalQuestion, EvalReport, EvalRun, SupportMessage } from '../services/types';

const SAMPLE: EvalQuestion[] = [
  { question: 'How many days of annual leave do employees get?', expectedDocument: 'employee_handbook.txt', expectedKeywords: ['25 days'], answerable: true },
  { question: 'How long can unused leave be carried over?', expectedDocument: 'employee_handbook.txt', expectedKeywords: ['three months'], answerable: true },
  { question: 'What is the capital of Mars?', answerable: false },
];

const CARDS: { key: string; label: string; hint: string; kind: 'pct' | 'ms' | 'num' }[] = [
  { key: 'recallAtK', label: 'Recall@K', hint: 'Relevant passage found in the top K', kind: 'pct' },
  { key: 'mrr', label: 'MRR', hint: 'How high the first relevant passage ranks (1 = top)', kind: 'num' },
  { key: 'precisionAtK', label: 'Precision@K', hint: 'Share of top K that is relevant', kind: 'pct' },
  { key: 'falseRefusalRate', label: 'False refusals', hint: 'Answerable questions the system declined', kind: 'pct' },
  { key: 'noAnswerAccuracy', label: 'No-answer accuracy', hint: 'Unanswerable questions correctly declined', kind: 'pct' },
  { key: 'citationCorrectness', label: 'Citation correctness', hint: 'Cited passages that are relevant (needs answers)', kind: 'pct' },
  { key: 'latencyP50Ms', label: 'Latency p50', hint: 'Median time per question', kind: 'ms' },
  { key: 'latencyP95Ms', label: 'Latency p95', hint: '95% of questions finish within', kind: 'ms' },
];

function fmt(kind: 'pct' | 'ms' | 'num', v: unknown): string {
  if (v === null || v === undefined) return '—';
  if (kind === 'pct') return percent(v);
  if (kind === 'ms') return `${v} ms`;
  return typeof v === 'number' ? v.toFixed(3) : String(v);
}

function Metrics({ metrics }: { metrics: EvalMetrics }) {
  const notes = Array.isArray(metrics.notes) ? (metrics.notes as string[]) : [];
  return (
    <>
      <div className="metrics">
        {CARDS.map((c) => (
          <div key={c.key} className="metric" title={c.hint}>
            <span className="metric-value">{fmt(c.kind, metrics[c.key])}</span>
            <span className="metric-label">{c.label}</span>
          </div>
        ))}
      </div>
      <p className="muted small">
        {String(metrics.datasetSize)} questions ({String(metrics.answerableQuestions)} answerable, {String(metrics.unanswerableQuestions)} not) · K={String(metrics.k)} ·
        threshold {String(metrics.minRelevanceThreshold)} · embeddings {String(metrics.embeddingModel)} · errors {String(metrics.errors)}
      </p>
      {notes.length > 0 && <ul className="notes">{notes.map((n) => <li key={n}>{n}</li>)}</ul>}
    </>
  );
}

function Evaluation() {
  const { spaces, space } = useSession();
  const { push } = useToast();
  const [spaceId, setSpaceId] = useState(space?.id ?? '');
  const [k, setK] = useState(5);
  const [generate, setGenerate] = useState(false);
  const [dataset, setDataset] = useState(JSON.stringify(SAMPLE, null, 2));
  const [running, setRunning] = useState(false);
  const [report, setReport] = useState<EvalReport | null>(null);
  const [history, setHistory] = useState<EvalRun[]>([]);

  const loadHistory = useCallback(async () => { try { setHistory(await api.evaluationRuns()); } catch { /* optional */ } }, []);
  useEffect(() => { void loadHistory(); }, [loadHistory]);

  async function run() {
    let questions: EvalQuestion[];
    try {
      const parsed: unknown = JSON.parse(dataset);
      if (!Array.isArray(parsed) || parsed.length === 0) throw new Error('empty');
      questions = parsed as EvalQuestion[];
    } catch { push('The dataset must be a non-empty JSON array of questions.', 'error'); return; }
    setRunning(true);
    try { setReport(await api.runEvaluation({ spaceId, k, generateAnswers: generate, questions })); void loadHistory(); }
    catch (e) { push(e instanceof ApiError ? e.message : 'The evaluation failed.', 'error'); }
    finally { setRunning(false); }
  }

  return (
    <>
      <div className="card pad">
        <h2>Run an evaluation</h2>
        <p className="muted small">Measures retrieval quality on a labelled question set against a knowledge space. Upload the benchmark documents first (see <code>evaluation/dataset</code>).</p>
        <div className="form-row">
          <label>Knowledge space
            <select value={spaceId} onChange={(e) => setSpaceId(e.target.value)}>{spaces.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</select>
          </label>
          <label>K (passages)<input type="number" min={1} max={20} value={k} onChange={(e) => setK(Number(e.target.value))} /></label>
          <label className="check"><input type="checkbox" checked={generate} onChange={(e) => setGenerate(e.target.checked)} /> Also generate answers (uses the AI model; max 25 questions)</label>
        </div>
        <label>Questions (JSON)
          <textarea className="code" rows={10} value={dataset} onChange={(e) => setDataset(e.target.value)} spellCheck={false} />
        </label>
        <button className="btn btn-primary" onClick={() => void run()} disabled={running || !spaceId}>{running ? 'Running…' : 'Run evaluation'}</button>
      </div>
      {report && <div className="card pad"><h2>Results</h2><Metrics metrics={report.metrics} /></div>}
      <div className="card pad">
        <h2>Previous runs</h2>
        {history.length === 0 && <p className="muted">No runs yet.</p>}
        {history.map((r) => (
          <details key={r.id} className="run">
            <summary>{formatDate(r.createdAt)} — {r.datasetSize} questions, K={r.k} — recall {percent(r.metrics.recallAtK)}, p95 {String(r.metrics.latencyP95Ms ?? '—')} ms</summary>
            <Metrics metrics={r.metrics} />
          </details>
        ))}
      </div>
    </>
  );
}

function SupportInbox() {
  const [items, setItems] = useState<SupportMessage[] | null>(null);
  useEffect(() => { api.supportMessages().then(setItems).catch(() => setItems([])); }, []);
  return (
    <div className="card pad">
      <h2>Support inbox</h2>
      {items === null && <div className="skeleton"><span /><span /></div>}
      {items?.length === 0 && <p className="muted">No messages.</p>}
      {items?.map((m) => (
        <article key={m.id} className="inbox-item">
          <header><strong>{m.subject}</strong><span className="muted small">{formatDate(m.createdAt)} · {m.status.toLowerCase().replace('_', ' ')}</span></header>
          <p className="muted small">{m.name} · <a href={`mailto:${m.email}`}>{m.email}</a></p>
          <p className="prewrap">{m.message}</p>
        </article>
      ))}
    </div>
  );
}

function SystemCheck() {
  const { push } = useToast();
  const [result, setResult] = useState<Diagnostics | null>(null);
  const [running, setRunning] = useState(false);

  async function run() {
    setRunning(true);
    try { setResult(await api.diagnostics()); }
    catch (e) { push(e instanceof ApiError ? e.message : 'The system check could not run.', 'error'); }
    finally { setRunning(false); }
  }

  return (
    <div className="card pad">
      <h2>System check</h2>
      <p className="muted small">Tests the database, pgvector and a live call to the embedding and chat models. Run this first if uploads fail or answers are unavailable.</p>
      <button className="btn btn-primary" onClick={() => void run()} disabled={running}>{running ? 'Checking…' : 'Run system check'}</button>
      {result && (
        <>
          <p className="muted small" style={{ marginTop: '0.9rem' }}>
            Provider <strong>{result.provider}</strong> · chat model <strong>{result.chatModel || '—'}</strong> · embeddings <strong>{result.embeddingModel}</strong>
            {result.endpointHost ? <> · endpoint <strong>{result.endpointHost}</strong></> : null}
          </p>
          <div className={`notice ${result.allOk ? 'notice-ok' : 'notice-error'}`} role="status">
            {result.allOk ? 'Everything is working.' : 'Something needs attention — see the details below.'}
          </div>
          <ul className="checks">
            {result.checks.map((c) => (
              <li key={c.name}>
                <span className={`badge ${c.ok ? 'badge-completed' : 'badge-failed'}`}>{c.ok ? 'OK' : 'FAILED'}</span>
                <div><strong>{c.name}</strong> <span className="muted small">({c.latencyMs} ms)</span>
                  <div className="small prewrap">{c.detail}</div>
                  {c.hint && <div className="small hint">{c.hint}</div>}</div>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  );
}

export default function AdminPage() {
  const [tab, setTab] = useState<'eval' | 'support' | 'system'>('system');
  return (
    <div className="page">
      <div className="page-head"><div><h1>Administration</h1><p className="muted">Quality measurement and support requests.</p></div></div>
      <div className="tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'system'} className={tab === 'system' ? 'active' : ''} onClick={() => setTab('system')}>System check</button>
        <button role="tab" aria-selected={tab === 'eval'} className={tab === 'eval' ? 'active' : ''} onClick={() => setTab('eval')}>Evaluation</button>
        <button role="tab" aria-selected={tab === 'support'} className={tab === 'support' ? 'active' : ''} onClick={() => setTab('support')}>Support inbox</button>
      </div>
      {tab === 'system' ? <SystemCheck /> : tab === 'eval' ? <Evaluation /> : <SupportInbox />}
    </div>
  );
}
