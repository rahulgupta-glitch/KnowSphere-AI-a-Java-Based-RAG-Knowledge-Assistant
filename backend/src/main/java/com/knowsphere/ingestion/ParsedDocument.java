package com.knowsphere.ingestion;

import java.util.List;

/** Extracted text with source metadata. {@code page} is null for formats without pages (DOCX, TXT). */
public record ParsedDocument(List<PageText> pages) {
    public record PageText(Integer page, String section, String text) {}
}
