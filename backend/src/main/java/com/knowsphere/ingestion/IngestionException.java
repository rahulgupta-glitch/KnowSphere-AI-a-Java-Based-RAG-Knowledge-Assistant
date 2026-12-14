package com.knowsphere.ingestion;

/** A processing failure whose message is safe to show to the document owner. */
public class IngestionException extends RuntimeException {
    public IngestionException(String safeMessage) { super(safeMessage); }
    public IngestionException(String safeMessage, Throwable cause) { super(safeMessage, cause); }
}
