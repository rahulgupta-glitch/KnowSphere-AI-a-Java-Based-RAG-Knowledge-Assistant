package com.knowsphere.rag;

import java.util.UUID;

/** {@code documentId} is optional: when set, only passages of that one document are searched. */
public record RetrievalRequest(UUID userId, UUID spaceId, String query, int topK, UUID documentId) {
    public RetrievalRequest(UUID userId, UUID spaceId, String query, int topK) { this(userId, spaceId, query, topK, null); }
}
