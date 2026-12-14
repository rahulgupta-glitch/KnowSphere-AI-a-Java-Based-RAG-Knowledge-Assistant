import type {
  AuthResponse, ChatResponse, ContactPayload, ConversationDetail, ConversationSummary, Diagnostics, DocumentItem, EvalReport,
  EvalRequest, EvalRun, Member, Source, Space, SupportMessage, UserProfile,
} from './types';

const BASE = '/api/v1';
const TOKEN_KEY = 'ks_token';

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string, public requestId?: string,
              public fieldErrors?: Record<string, string>) {
    super(message);
  }
}

let token: string | null = readToken();
let unauthorizedHandler: (() => void) | null = null;

function readToken(): string | null {
  try { return sessionStorage.getItem(TOKEN_KEY); } catch { return null; }
}
export function setToken(value: string | null): void {
  token = value;
  try { value ? sessionStorage.setItem(TOKEN_KEY, value) : sessionStorage.removeItem(TOKEN_KEY); } catch { /* storage blocked */ }
}
export function hasToken(): boolean { return token !== null; }
export function onUnauthorized(handler: () => void): void { unauthorizedHandler = handler; }

/** Turns any failed response (or network failure) into a friendly ApiError. Never exposes raw server text. */
async function toError(res: Response): Promise<ApiError> {
  try {
    const body = await res.json();
    return new ApiError(res.status, body.code ?? 'error', body.message ?? 'Something went wrong.', body.requestId, body.fieldErrors);
  } catch {
    return new ApiError(res.status, 'error', res.status >= 500 ? 'The service is temporarily unavailable.' : 'Something went wrong.');
  }
}

async function request<T>(path: string, init: RequestInit = {}, signal?: AbortSignal): Promise<T> {
  const headers = new Headers(init.headers);
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  let res: Response;
  try {
    res = await fetch(`${BASE}${path}`, { ...init, headers, signal });
  } catch (e) {
    if ((e as Error).name === 'AbortError') throw e;
    throw new ApiError(0, 'network', 'Cannot reach the server. Check your connection and try again.');
  }
  if (res.status === 401 && token) { setToken(null); unauthorizedHandler?.(); }
  if (!res.ok) throw await toError(res);
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

const json = (body: unknown): RequestInit => ({ method: 'POST', body: JSON.stringify(body) });

export const api = {
  register: (email: string, displayName: string, password: string) =>
    request<AuthResponse>('/auth/register', json({ email, displayName, password })),
  login: (email: string, password: string) => request<AuthResponse>('/auth/login', json({ email, password })),
  me: (signal?: AbortSignal) => request<UserProfile>('/auth/me', {}, signal),

  spaces: () => request<Space[]>('/spaces'),
  createSpace: (name: string) => request<{ id: string }>('/spaces', json({ name })),
  members: (spaceId: string) => request<Member[]>(`/spaces/${spaceId}/members`),
  addMember: (spaceId: string, email: string) => request<{ message: string }>(`/spaces/${spaceId}/members`, json({ email })),
  removeMember: (spaceId: string, userId: string) => request<void>(`/spaces/${spaceId}/members/${userId}`, { method: 'DELETE' }),

  documents: (spaceId: string, signal?: AbortSignal) => request<DocumentItem[]>(`/documents?spaceId=${encodeURIComponent(spaceId)}`, {}, signal),
  deleteDocument: (id: string) => request<void>(`/documents/${id}`, { method: 'DELETE' }),
  reindexDocument: (id: string) => request<DocumentItem>(`/documents/${id}/reindex`, { method: 'POST' }),
  /** XHR (not fetch) because fetch cannot report upload progress. */
  uploadDocument(spaceId: string, file: File, onProgress?: (fraction: number) => void): Promise<DocumentItem> {
    return new Promise((resolve, reject) => {
      const form = new FormData();
      form.append('spaceId', spaceId);
      form.append('file', file);
      const xhr = new XMLHttpRequest();
      xhr.open('POST', `${BASE}/documents`);
      if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
      xhr.upload.onprogress = (e) => { if (e.lengthComputable) onProgress?.(e.loaded / e.total); };
      xhr.onerror = () => reject(new ApiError(0, 'network', 'Upload failed. Check your connection and try again.'));
      xhr.onload = () => {
        let body: Record<string, unknown> = {};
        try { body = JSON.parse(xhr.responseText); } catch { /* not json */ }
        if (xhr.status === 401) { setToken(null); unauthorizedHandler?.(); }
        if (xhr.status >= 200 && xhr.status < 300) resolve(body as unknown as DocumentItem);
        else reject(new ApiError(xhr.status, String(body.code ?? 'error'), String(body.message ?? 'Upload failed.'), body.requestId as string | undefined));
      };
      xhr.send(form);
    });
  },
  source: (chunkId: string, signal?: AbortSignal) => request<Source>(`/chunks/${chunkId}`, {}, signal),

  chat: (spaceId: string, question: string, conversationId: string | null, documentId: string | null, signal?: AbortSignal) =>
    request<ChatResponse>('/chat', { ...json({ spaceId, question, conversationId, documentId }) }, signal),
  conversations: () => request<ConversationSummary[]>('/conversations'),
  conversation: (id: string, signal?: AbortSignal) => request<ConversationDetail>(`/conversations/${id}`, {}, signal),
  deleteConversation: (id: string) => request<void>(`/conversations/${id}`, { method: 'DELETE' }),

  contact: (payload: ContactPayload) => request<{ message: string }>('/support/contact', json(payload)),
  supportMessages: () => request<SupportMessage[]>('/support/messages'),
  runEvaluation: (payload: EvalRequest) => request<EvalReport>('/evaluation/run', json(payload)),
  evaluationRuns: () => request<EvalRun[]>('/evaluation/runs'),
  diagnostics: () => request<Diagnostics>('/admin/diagnostics'),
};
