export interface UserProfile { id: string; email: string; displayName: string; role: 'USER' | 'ADMIN'; }
export interface AuthResponse { token: string; expiresInSeconds: number; user: UserProfile; }
export interface Space { id: string; name: string; role: 'OWNER' | 'MEMBER'; documentCount: number; }
export interface Member { userId: string; displayName: string; email: string; role: 'OWNER' | 'MEMBER'; }
export type DocStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
export interface DocumentItem {
  id: string; spaceId: string; name: string; status: DocStatus; errorMessage: string | null;
  sizeBytes: number; pageCount: number | null; chunkCount: number; createdAt: string; canManage: boolean;
}
export interface Citation {
  label: string; documentId: string; documentName: string; page: number | null; section: string | null;
  chunkId: string; snippet: string;
}
export type AnswerStatus = 'answered' | 'insufficient_evidence';
export interface ChatResponse {
  conversationId: string; messageId: string; answer: string; citations: Citation[]; status: AnswerStatus; latencyMs: number;
}
export interface ConversationSummary { id: string; spaceId: string; title: string; updatedAt: string; }
export interface Message {
  id: string; role: 'USER' | 'ASSISTANT'; content: string; status: string | null; citations: Citation[]; createdAt: string;
}
export interface ConversationDetail { id: string; spaceId: string; title: string; messages: Message[]; }
export interface Source { chunkId: string; documentId: string; documentName: string; page: number | null; section: string | null; content: string; }
export interface ContactPayload { name: string; email: string; subject: string; message: string; }
export interface SupportMessage { id: string; name: string; email: string; subject: string; message: string; status: string; createdAt: string; }
export interface EvalQuestion { question: string; expectedDocument?: string; expectedKeywords?: string[]; answerable?: boolean; }
export interface EvalRequest { spaceId: string; k?: number; generateAnswers?: boolean; questions: EvalQuestion[]; }
export type EvalMetrics = Record<string, number | string | boolean | string[] | null>;
export interface EvalReport { id: string; metrics: EvalMetrics; }
export interface EvalRun { id: string; spaceId: string; datasetSize: number; k: number; metrics: EvalMetrics; createdAt: string; }
export interface DiagnosticCheck { name: string; ok: boolean; detail: string; hint: string | null; latencyMs: number; }
export interface Diagnostics { provider: string; chatModel: string; embeddingModel: string; endpointHost: string; allOk: boolean; checks: DiagnosticCheck[]; }
