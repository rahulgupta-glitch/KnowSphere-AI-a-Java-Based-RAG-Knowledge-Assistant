import { useCallback, useEffect, useRef, useState, type DragEvent, type FormEvent } from 'react';
import { useSession } from '../auth/SessionContext';
import { useToast } from '../components/Toasts';
import { ACCEPTED_EXTENSIONS, MAX_UPLOAD_BYTES } from '../config';
import { extensionOf, formatBytes, formatDate } from '../lib/format';
import { api, ApiError } from '../services/api';
import type { DocumentItem, Member } from '../services/types';

interface Upload { key: string; name: string; progress: number; error?: string; done?: boolean; }
const ACTIVE = new Set(['PENDING', 'PROCESSING']);

function StatusBadge({ doc }: { doc: DocumentItem }) {
  const label = { PENDING: 'Queued', PROCESSING: 'Indexing…', COMPLETED: 'Ready', FAILED: 'Failed' }[doc.status];
  return <span className={`badge badge-${doc.status.toLowerCase()}`} title={doc.errorMessage ?? undefined}>{label}</span>;
}

export default function LibraryPage() {
  const { space, refreshSpaces, setSpaceId } = useSession();
  const { push } = useToast();
  const [docs, setDocs] = useState<DocumentItem[] | null>(null);
  const [uploads, setUploads] = useState<Upload[]>([]);
  const [dragging, setDragging] = useState(false);
  const [members, setMembers] = useState<Member[]>([]);
  const [shareEmail, setShareEmail] = useState('');
  const [newSpace, setNewSpace] = useState('');
  const fileInput = useRef<HTMLInputElement>(null);
  const isOwner = space?.role === 'OWNER';
  const spaceId = space?.id;

  const load = useCallback(async (signal?: AbortSignal) => {
    if (!spaceId) return;
    try { setDocs(await api.documents(spaceId, signal)); }
    catch (e) { if ((e as Error).name !== 'AbortError') push(e instanceof ApiError ? e.message : 'Could not load documents.', 'error'); }
  }, [spaceId, push]);

  useEffect(() => { setDocs(null); const c = new AbortController(); void load(c.signal); return () => c.abort(); }, [load]);

  // Poll only while something is being processed; back off from 1.5 s to 5 s so an idle page costs nothing.
  const hasActive = docs?.some((d) => ACTIVE.has(d.status)) ?? false;
  useEffect(() => {
    if (!hasActive) return;
    let delay = 1500; let timer = 0; let stopped = false;
    const tick = async () => {
      await load();
      if (stopped) return;
      delay = Math.min(delay * 1.3, 5000);
      timer = window.setTimeout(tick, delay);
    };
    timer = window.setTimeout(tick, delay);
    return () => { stopped = true; window.clearTimeout(timer); };
  }, [hasActive, load]);

  const loadMembers = useCallback(async () => {
    if (!spaceId || !isOwner) { setMembers([]); return; }
    try { setMembers(await api.members(spaceId)); } catch { setMembers([]); }
  }, [spaceId, isOwner]);
  useEffect(() => { void loadMembers(); }, [loadMembers]);

  async function uploadFiles(files: FileList | File[]) {
    if (!spaceId) return;
    for (const file of Array.from(files)) {
      const key = `${file.name}-${Date.now()}-${Math.random()}`;
      const problem = !ACCEPTED_EXTENSIONS.includes(extensionOf(file.name)) ? 'Only PDF, DOCX and TXT files are supported.'
        : file.size > MAX_UPLOAD_BYTES ? `File is larger than ${formatBytes(MAX_UPLOAD_BYTES)}.` : file.size === 0 ? 'File is empty.' : undefined;
      if (problem) { setUploads((u) => [...u, { key, name: file.name, progress: 0, error: problem }]); push(`“${file.name}”: ${problem}`, 'error'); continue; }
      setUploads((u) => [...u, { key, name: file.name, progress: 0 }]);
      try {
        await api.uploadDocument(spaceId, file, (f) => setUploads((u) => u.map((x) => (x.key === key ? { ...x, progress: f } : x))));
        setUploads((u) => u.map((x) => (x.key === key ? { ...x, progress: 1, done: true } : x)));
        push(`“${file.name}” uploaded — indexing has started.`, 'success');
        await load();
        void refreshSpaces();
      } catch (e) {
        const msg = e instanceof ApiError ? e.message : 'Upload failed.';
        setUploads((u) => u.map((x) => (x.key === key ? { ...x, error: msg } : x)));
        push(`“${file.name}”: ${msg}`, 'error');
      }
    }
    window.setTimeout(() => setUploads((u) => u.filter((x) => !x.done)), 3000);
  }

  function onDrop(e: DragEvent) { e.preventDefault(); setDragging(false); if (isOwner) void uploadFiles(e.dataTransfer.files); }

  async function remove(d: DocumentItem) {
    if (!window.confirm(`Delete “${d.name}”? Its indexed passages will be removed too.`)) return;
    try { await api.deleteDocument(d.id); setDocs((l) => l?.filter((x) => x.id !== d.id) ?? null); void refreshSpaces(); push('Document deleted.', 'success'); }
    catch (e) { push(e instanceof ApiError ? e.message : 'Could not delete the document.', 'error'); }
  }

  async function reindex(d: DocumentItem) {
    try { const upd = await api.reindexDocument(d.id); setDocs((l) => l?.map((x) => (x.id === d.id ? upd : x)) ?? null); }
    catch (e) { push(e instanceof ApiError ? e.message : 'Could not re-index the document.', 'error'); }
  }

  async function share(e: FormEvent) {
    e.preventDefault();
    if (!spaceId || !shareEmail.trim()) return;
    try { const r = await api.addMember(spaceId, shareEmail.trim()); push(r.message, 'success'); setShareEmail(''); await loadMembers(); }
    catch (err) { push(err instanceof ApiError ? err.message : 'Could not share the space.', 'error'); }
  }

  async function createSpace(e: FormEvent) {
    e.preventDefault();
    if (!newSpace.trim()) return;
    try { const { id } = await api.createSpace(newSpace.trim()); await refreshSpaces(); setSpaceId(id); setNewSpace(''); push('Knowledge space created.', 'success'); }
    catch (err) { push(err instanceof ApiError ? err.message : 'Could not create the space.', 'error'); }
  }

  if (!space) return <div className="page"><p>No knowledge space is available.</p></div>;

  return (
    <div className="page">
      <div className="page-head">
        <div><h1>{space.name}</h1><p className="muted">{isOwner ? 'You own this space.' : 'Shared with you — you can ask questions but not change it.'}</p></div>
        <span className={`badge ${isOwner ? 'badge-completed' : 'badge-pending'}`}>{isOwner ? 'Owner' : 'Shared'}</span>
      </div>

      {isOwner && (
        <div className={`dropzone${dragging ? ' drag' : ''}`} onDragOver={(e) => { e.preventDefault(); setDragging(true); }}
          onDragLeave={() => setDragging(false)} onDrop={onDrop}>
          <p><strong>Drop files here</strong> or <button className="link" onClick={() => fileInput.current?.click()}>browse</button></p>
          <p className="muted small">PDF, DOCX or TXT · up to {formatBytes(MAX_UPLOAD_BYTES)} · duplicates are detected automatically</p>
          <input ref={fileInput} type="file" hidden multiple accept=".pdf,.docx,.txt"
            onChange={(e) => { if (e.target.files) void uploadFiles(e.target.files); e.target.value = ''; }} />
        </div>
      )}

      {uploads.length > 0 && (
        <ul className="uploads" aria-live="polite">
          {uploads.map((u) => (
            <li key={u.key}>
              <span className="trunc">{u.name}</span>
              {u.error ? <span className="field-error">{u.error}</span> : <progress value={u.progress} max={1} aria-label={`Uploading ${u.name}`} />}
            </li>
          ))}
        </ul>
      )}

      <div className="card">
        <table className="table">
          <thead><tr><th>Document</th><th>Status</th><th className="hide-sm">Details</th><th className="hide-sm">Added</th>{isOwner && <th />}</tr></thead>
          <tbody>
            {docs === null && <tr><td colSpan={5}><div className="skeleton"><span /><span /></div></td></tr>}
            {docs?.length === 0 && <tr><td colSpan={5} className="muted pad">No documents yet.</td></tr>}
            {docs?.map((d) => (
              <tr key={d.id}>
                <td><span className="file-ext">{extensionOf(d.name)}</span> <span className="trunc strong">{d.name}</span>
                  {d.status === 'FAILED' && d.errorMessage && <div className="field-error">{d.errorMessage}</div>}</td>
                <td><StatusBadge doc={d} /></td>
                <td className="hide-sm muted small">{formatBytes(d.sizeBytes)}{d.status === 'COMPLETED' ? ` · ${d.pageCount ? `${d.pageCount} pages · ` : ''}${d.chunkCount} passages` : ''}</td>
                <td className="hide-sm muted small">{formatDate(d.createdAt)}</td>
                {isOwner && (
                  <td className="actions">
                    <button className="btn btn-quiet" disabled={ACTIVE.has(d.status)} onClick={() => void reindex(d)}>Re-index</button>
                    <button className="btn btn-quiet danger" onClick={() => void remove(d)}>Delete</button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="two-col">
        {isOwner && (
          <div className="card pad">
            <h2>Share this space</h2>
            <p className="muted small">People you add can ask questions and read cited passages. They cannot upload or delete.</p>
            <form className="inline-form" onSubmit={share}>
              <input type="email" placeholder="colleague@company.com" value={shareEmail} onChange={(e) => setShareEmail(e.target.value)} maxLength={254} />
              <button className="btn" disabled={!shareEmail.trim()}>Add</button>
            </form>
            <ul className="members">
              {members.map((m) => (
                <li key={m.userId}><span><strong>{m.displayName}</strong> <span className="muted small">{m.email}</span></span>
                  {m.role === 'OWNER' ? <span className="badge badge-completed">Owner</span>
                    : <button className="btn btn-quiet danger" onClick={async () => { await api.removeMember(space.id, m.userId); await loadMembers(); }}>Remove</button>}</li>
              ))}
            </ul>
          </div>
        )}
        <div className="card pad">
          <h2>New knowledge space</h2>
          <p className="muted small">Keep different topics or teams separate. Each space has its own documents and members.</p>
          <form className="inline-form" onSubmit={createSpace}>
            <input placeholder="e.g. HR policies" value={newSpace} onChange={(e) => setNewSpace(e.target.value)} maxLength={120} />
            <button className="btn" disabled={!newSpace.trim()}>Create</button>
          </form>
        </div>
      </div>
    </div>
  );
}
