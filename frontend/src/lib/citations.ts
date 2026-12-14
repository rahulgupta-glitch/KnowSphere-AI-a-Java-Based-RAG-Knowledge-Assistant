/** Pure helpers for rendering answers safely (no HTML injection: output is plain data rendered by React). */

export type AnswerSegment = { kind: 'text'; text: string } | { kind: 'cite'; label: string };

const MARKER = /\[(S\d{1,2})\]/g;

/** Splits "Two days [S1][S2]." into text and citation segments. */
export function splitAnswer(text: string): AnswerSegment[] {
  const out: AnswerSegment[] = [];
  let last = 0;
  for (const m of text.matchAll(MARKER)) {
    const idx = m.index ?? 0;
    if (idx > last) out.push({ kind: 'text', text: text.slice(last, idx) });
    out.push({ kind: 'cite', label: m[1] });
    last = idx + m[0].length;
  }
  if (last < text.length) out.push({ kind: 'text', text: text.slice(last) });
  return out;
}

export type HighlightPart = { text: string; hit: boolean };

const STOP = new Set(['the', 'and', 'for', 'are', 'was', 'what', 'how', 'who', 'when', 'where', 'why', 'does', 'did', 'can', 'with', 'about', 'that', 'this', 'from', 'have', 'has', 'you', 'your']);

export function queryTerms(question: string): string[] {
  const words = question.toLowerCase().match(/[\p{L}\p{N}]{3,}/gu) ?? [];
  return [...new Set(words.filter((w) => !STOP.has(w)))];
}

/** Marks which words of a source passage also appear in the question (the "highlighter" effect). */
export function highlight(text: string, terms: string[]): HighlightPart[] {
  if (terms.length === 0) return [{ text, hit: false }];
  const stems = terms.map((t) => t.replace(/(ies|ing|ed|es|s)$/u, ''));
  const parts: HighlightPart[] = [];
  for (const piece of text.split(/(\s+)/)) {
    const word = piece.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
    const hit = word.length >= 3 && stems.some((s) => s.length >= 3 && word.startsWith(s));
    const prev = parts[parts.length - 1];
    if (prev && prev.hit === hit) prev.text += piece; else parts.push({ text: piece, hit });
  }
  return parts;
}

export function citationTitle(c: { documentName: string; page: number | null; section: string | null }): string {
  if (c.page != null) return `${c.documentName}, p. ${c.page}`;
  if (c.section) return `${c.documentName}, ${c.section}`;
  return c.documentName;
}
