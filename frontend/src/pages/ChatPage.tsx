import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { useSession } from '../auth/SessionContext';
import MessageBubble, { type ChatMessage } from '../components/MessageBubble';
import SourcePanel from '../components/SourcePanel';
import { useToast } from '../components/Toasts';
import { queryTerms } from '../lib/citations';
import { api, ApiError } from '../services/api';
import type { Citation, ConversationSummary, DocumentItem } from '../services/types';

const MAX_QUESTION = 2000;
const EXAMPLES = ['Summarise the documents in this space.', 'What topics are covered?', 'Ask something specific, e.g. a number, deadline or rule from your document.'];

export default function ChatPage() {
  const { space, spaces, setSpaceId } = useSession();
  const { push } = useToast();
  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [selected, setSelected] = useState<{ citation: Citation; question: string } | null>(null);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [docs, setDocs] = useState<DocumentItem[]>([]);
  const [docId, setDocId] = useState('');                  // '' = search all documents in the space
  const bottomRef = useRef<HTMLDivElement>(null);
  const abortRef = useRef<AbortController | null>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);

  const loadConversations = useCallback(async () => {
    try { setConversations(await api.conversations()); } catch { /* sidebar is optional; chat still works */ }
  }, []);

  useEffect(() => { void loadConversations(); return () => abortRef.current?.abort(); }, [loadConversations]);

  // Documents of the selected space, so a question can be limited to one of them.
  const spaceIdForDocs = space?.id;
  useEffect(() => {
    setDocId('');
    setDocs([]);
    if (!spaceIdForDocs) return;
    const ctrl = new AbortController();
    api.documents(spaceIdForDocs, ctrl.signal)
      .then((list) => setDocs(list.filter((d) => d.status === 'COMPLETED')))
      .catch(() => { /* the selector is optional */ });
    return () => ctrl.abort();
  }, [spaceIdForDocs, space?.documentCount]);
  useEffect(() => { bottomRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }); }, [messages]);

  // Auto-grow the input without causing layout thrash on every keystroke.
  useEffect(() => {
    const el = textareaRef.current;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 180)}px`;
  }, [input]);

  const newChat = useCallback(() => {
    abortRef.current?.abort();
    setActiveId(null); setMessages([]); setSelected(null); setSidebarOpen(false);
    textareaRef.current?.focus();
  }, []);

  // Switching knowledge space starts a fresh conversation (a conversation is bound to one space).
  const lastSpace = useRef<string | undefined>(space?.id);
  useEffect(() => {
    if (lastSpace.current !== space?.id) { lastSpace.current = space?.id; newChat(); }
  }, [space?.id, newChat]);

  async function openConversation(c: ConversationSummary) {
    abortRef.current?.abort();
    setSidebarOpen(false); setSelected(null);
    try {
      const detail = await api.conversation(c.id);
      if (spaces.some((s) => s.id === detail.spaceId)) { lastSpace.current = detail.spaceId; setSpaceId(detail.spaceId); }
      setActiveId(detail.id);
      setMessages(detail.messages.map((m) => ({ id: m.id, role: m.role, content: m.content, status: m.status, citations: m.citations })));
    } catch (e) { push(e instanceof ApiError ? e.message : 'Could not open the conversation.', 'error'); }
  }

  async function removeConversation(id: string) {
    if (!window.confirm('Delete this conversation?')) return;
    try {
      await api.deleteConversation(id);
      setConversations((l) => l.filter((c) => c.id !== id));
      if (id === activeId) newChat();
    } catch (e) { push(e instanceof ApiError ? e.message : 'Could not delete the conversation.', 'error'); }
  }

  async function send(text: string) {
    const question = text.trim();
    if (!question || sending || !space) return;
    const tempUser: ChatMessage = { id: `u-${Date.now()}`, role: 'USER', content: question, citations: [] };
    const tempAi: ChatMessage = { id: `p-${Date.now()}`, role: 'ASSISTANT', content: '', citations: [], pending: true };
    setMessages((m) => [...m, tempUser, tempAi]);
    setInput(''); setSending(true);
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    try {
      const res = await api.chat(space.id, question, activeId, docId || null, ctrl.signal);
      setActiveId(res.conversationId);
      setMessages((m) => m.map((x) => (x.id === tempAi.id
        ? { id: res.messageId, role: 'ASSISTANT', content: res.answer, status: res.status, citations: res.citations } : x)));
      void loadConversations();
    } catch (e) {
      if ((e as Error).name === 'AbortError') return;
      setMessages((m) => m.filter((x) => x.id !== tempAi.id && x.id !== tempUser.id));
      setInput(question);                                  // give the question back so nothing is lost
      push(e instanceof ApiError ? e.message : 'Could not get an answer. Please try again.', 'error');
    } finally {
      setSending(false);
    }
  }

  function onKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); void send(input); }
  }

  const lastQuestion = useMemo(() => [...messages].reverse().find((m) => m.role === 'USER')?.content ?? '', [messages]);
  const openSource = useCallback((c: Citation) => setSelected({ citation: c, question: lastQuestion }), [lastQuestion]);
  const noDocs = space !== null && space.documentCount === 0;

  return (
    <div className={`chat${selected ? ' with-source' : ''}`}>
      <aside className={`convo-list${sidebarOpen ? ' open' : ''}`} aria-label="Conversations">
        <button className="btn btn-primary block" onClick={newChat}>＋ New conversation</button>
        <ul>
          {conversations.map((c) => (
            <li key={c.id} className={c.id === activeId ? 'active' : ''}>
              <button className="convo-title" onClick={() => void openConversation(c)} title={c.title}>{c.title}</button>
              <button className="icon-btn" aria-label={`Delete conversation ${c.title}`} onClick={() => void removeConversation(c.id)}>🗑</button>
            </li>
          ))}
          {conversations.length === 0 && <li className="muted small pad">Your conversations will appear here.</li>}
        </ul>
      </aside>

      <section className="thread" aria-label="Conversation">
        <button className="btn btn-quiet sidebar-toggle" onClick={() => setSidebarOpen((o) => !o)}>☰ History</button>
        <div className="thread-scroll">
          {messages.length === 0 ? (
            <div className="empty">
              <h1>Ask {space ? <>“{space.name}”</> : 'your documents'} anything</h1>
              {noDocs ? (
                <p>This space has no documents yet. <Link to="/library">Add your first document</Link> and come back to ask questions.</p>
              ) : (
                <>
                  <p>Answers come only from your documents, with the page they came from.</p>
                  <div className="examples">{EXAMPLES.slice(0, 2).map((q) => <button key={q} className="example" onClick={() => void send(q)}>{q}</button>)}
                    <p className="muted small">{EXAMPLES[2]} Specific questions get the most precise, cited answers.</p></div>
                </>
              )}
            </div>
          ) : (
            messages.map((m) => <MessageBubble key={m.id} message={m} onOpenSource={openSource} activeChunk={selected?.citation.chunkId} />)
          )}
          <div ref={bottomRef} />
        </div>
        <form className="composer" onSubmit={(e) => { e.preventDefault(); void send(input); }}>
          <textarea ref={textareaRef} value={input} onChange={(e) => setInput(e.target.value.slice(0, MAX_QUESTION))} onKeyDown={onKeyDown}
            placeholder={noDocs ? 'Add a document to start asking questions' : 'Ask a question about your documents…'}
            rows={1} disabled={!space} aria-label="Your question" />
          {docs.length > 1 && (
            <label className="scope">
              <span>Search in</span>
              <select value={docId} onChange={(e) => setDocId(e.target.value)} aria-label="Limit the search to one document">
                <option value="">All documents ({docs.length})</option>
                {docs.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </label>
          )}
          <div className="composer-row">
            <span className="muted small">{input.length > MAX_QUESTION - 200 ? `${input.length}/${MAX_QUESTION}` : 'Enter to send · Shift+Enter for a new line'}</span>
            <button className="btn btn-primary" disabled={sending || !input.trim() || !space}>{sending ? 'Thinking…' : 'Ask'}</button>
          </div>
        </form>
      </section>

      {selected && <SourcePanel citation={selected.citation} terms={queryTerms(selected.question)} onClose={() => setSelected(null)} />}
    </div>
  );
}
