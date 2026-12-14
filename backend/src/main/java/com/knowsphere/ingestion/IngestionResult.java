package com.knowsphere.ingestion;

import java.util.UUID;

public record IngestionResult(UUID documentId, int pages, int chunks) {}
