import { describe, expect, it } from 'vitest';
import { citationTitle, highlight, queryTerms, splitAnswer } from './citations';
import { extensionOf, formatBytes, percent } from './format';

describe('splitAnswer', () => {
  it('separates text from citation markers', () => {
    expect(splitAnswer('Two days [S1][S2]. Done.')).toEqual([
      { kind: 'text', text: 'Two days ' }, { kind: 'cite', label: 'S1' }, { kind: 'cite', label: 'S2' }, { kind: 'text', text: '. Done.' },
    ]);
  });
  it('leaves text without markers untouched', () => {
    expect(splitAnswer('plain')).toEqual([{ kind: 'text', text: 'plain' }]);
  });
  it('never treats markup as anything but text', () => {
    const segs = splitAnswer('<img src=x onerror=alert(1)> [S1]');
    expect(segs[0]).toEqual({ kind: 'text', text: '<img src=x onerror=alert(1)> ' });
  });
});

describe('highlight', () => {
  it('marks passage words that match question terms', () => {
    const parts = highlight('Employees receive 25 days of annual leave.', queryTerms('How many days of annual leave?'));
    const hits = parts.filter((p) => p.hit).map((p) => p.text.trim());
    expect(hits.join(' ')).toContain('days');
    expect(hits.join(' ')).toContain('annual');
    expect(hits.join(' ')).toContain('leave');
  });
  it('returns one plain part when there are no terms', () => {
    expect(highlight('abc', [])).toEqual([{ text: 'abc', hit: false }]);
  });
});

describe('citationTitle', () => {
  it('prefers page, then section, then name', () => {
    expect(citationTitle({ documentName: 'a.pdf', page: 4, section: null })).toBe('a.pdf, p. 4');
    expect(citationTitle({ documentName: 'a.docx', page: null, section: 'Leave' })).toBe('a.docx, Leave');
    expect(citationTitle({ documentName: 'a.txt', page: null, section: null })).toBe('a.txt');
  });
});

describe('format helpers', () => {
  it('formats sizes, extensions and percentages', () => {
    expect(formatBytes(2048)).toBe('2.0 KB');
    expect(extensionOf('Report.FINAL.PDF')).toBe('pdf');
    expect(percent(0.5)).toBe('50.0%');
    expect(percent(null)).toBe('—');
  });
});
