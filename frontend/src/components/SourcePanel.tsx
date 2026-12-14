import { useEffect, useState } from 'react';
import { highlight } from '../lib/citations';
import { api } from '../services/api';
import type { Citation, Source } from '../services/types';

interface Props { citation: Citation; terms: string[]; onClose: () => void; }

/** Shows the exact passage behind a citation so an answer can be verified in one click. */
export default function SourcePanel({ citation, terms, onClose }: Props) {
  const [source, setSource] = useState<Source | null>(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    const ctrl = new AbortController();
    setSource(null);
    setError(false);
    api.source(citation.chunkId, ctrl.signal).then(setSource).catch((e: Error) => { if (e.name !== 'AbortError') setError(true); });
    return () => ctrl.abort();
  }, [citation.chunkId]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <aside className="source-panel" aria-label="Source passage">
      <div className="source-head">
        <div>
          <span className="chip chip-static">{citation.label}</span>
          <h2>{citation.documentName}</h2>
          <p className="muted">{citation.page != null ? `Page ${citation.page}` : citation.section ?? 'Document passage'}</p>
        </div>
        <button className="btn btn-quiet" onClick={onClose} aria-label="Close source panel">✕</button>
      </div>
      {error && <p className="notice notice-error">This passage is no longer available (the document may have been removed).</p>}
      {!source && !error && <div className="skeleton" aria-busy="true"><span /><span /><span /></div>}
      {source && (
        <blockquote className="passage">
          {highlight(source.content, terms).map((p, i) => (p.hit ? <mark key={i}>{p.text}</mark> : <span key={i}>{p.text}</span>))}
        </blockquote>
      )}
      <p className="muted small">Highlighted words also appear in your question.</p>
    </aside>
  );
}
