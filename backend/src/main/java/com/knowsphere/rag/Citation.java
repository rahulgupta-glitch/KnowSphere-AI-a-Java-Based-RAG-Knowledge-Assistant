package com.knowsphere.rag;

import java.util.UUID;

/** A source that supports the answer. {@code label} (e.g. "S1") matches the [S1] markers inside the answer text. */
public record Citation(String label, UUID documentId, String documentName, Integer page, String section,
                       UUID chunkId, String snippet) {}
