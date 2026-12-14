package com.knowsphere.ingestion;

import java.nio.file.Path;
import java.util.UUID;

public interface DocumentIngestionService {
    /** Parse, chunk, embed and index the file. Re-running for the same document replaces its chunks (idempotent). */
    IngestionResult ingest(UUID documentId, Path filePath);
}
