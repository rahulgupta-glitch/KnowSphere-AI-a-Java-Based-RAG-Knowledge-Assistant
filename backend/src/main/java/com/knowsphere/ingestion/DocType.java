package com.knowsphere.ingestion;

import java.util.Optional;

public enum DocType {
    PDF("pdf", "application/pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    TXT("txt", "text/plain");

    private final String extension;
    private final String contentType;

    DocType(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() { return extension; }
    public String contentType() { return contentType; }

    public static Optional<DocType> fromFileName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return Optional.empty();
        String ext = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        for (DocType t : values()) if (t.extension.equals(ext)) return Optional.of(t);
        return Optional.empty();
    }

    public static Optional<DocType> fromExtension(String ext) {
        for (DocType t : values()) if (t.extension.equals(ext)) return Optional.of(t);
        return Optional.empty();
    }
}
