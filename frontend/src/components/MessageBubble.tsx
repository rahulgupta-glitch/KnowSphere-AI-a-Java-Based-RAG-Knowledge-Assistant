import { memo } from 'react';
import { citationTitle, splitAnswer } from '../lib/citations';
import type { Citation } from '../services/types';

export interface ChatMessage {
  id: string;
  role: 'USER' | 'ASSISTANT';
  content: string;
  status?: string | null;
  citations: Citation[];
  pending?: boolean;
}

interface Props { message: ChatMessage; onOpenSource: (c: Citation) => void; activeChunk?: string; }

function AnswerText({ text, citations, onOpen }: { text: string; citations: Citation[]; onOpen: (c: Citation) => void }) {
  const byLabel = new Map(citations.map((c) => [c.label, c]));
  return (
    <>
      {text.split(/\n{2,}/).map((para, pi) => (
        <p key={pi}>
          {splitAnswer(para).map((seg, i) => {
            if (seg.kind === 'text') return <span key={i}>{seg.text}</span>;
            const c = byLabel.get(seg.label);
            return c
              ? <button key={i} className="chip" onClick={() => onOpen(c)} title={citationTitle(c)} aria-label={`Open source ${seg.label}: ${citationTitle(c)}`}>{seg.label.slice(1)}</button>
              : null;
          })}
        </p>
      ))}
    </>
  );
}

function MessageBubble({ message, onOpenSource, activeChunk }: Props) {
  if (message.role === 'USER') {
    return <div className="msg msg-user"><div className="bubble">{message.content}</div></div>;
  }
  if (message.pending) {
    return <div className="msg msg-ai"><div className="bubble thinking" aria-live="polite"><span className="dots"><i /><i /><i /></span> Searching your documents…</div></div>;
  }
  const insufficient = message.status === 'insufficient_evidence';
  return (
    <div className="msg msg-ai">
      <div className={`bubble answer${insufficient ? ' answer-none' : ''}`}>
        {insufficient && <div className="badge badge-warn">No supporting evidence</div>}
        <AnswerText text={message.content} citations={message.citations} onOpen={onOpenSource} />
        {message.citations.length > 0 && (
          <ul className="sources" aria-label="Sources">
            {message.citations.map((c) => (
              <li key={c.chunkId}>
                <button className={`source-card${activeChunk === c.chunkId ? ' active' : ''}`} onClick={() => onOpenSource(c)}>
                  <span className="chip chip-static">{c.label.slice(1)}</span>
                  <span className="source-text"><strong>{citationTitle(c)}</strong><small>{c.snippet}</small></span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

export default memo(MessageBubble);
