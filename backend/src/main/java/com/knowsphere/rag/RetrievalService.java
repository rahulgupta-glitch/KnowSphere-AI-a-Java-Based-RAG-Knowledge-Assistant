package com.knowsphere.rag;

import java.util.List;
import java.util.UUID;

public interface RetrievalService {
    List<RetrievedChunk> retrieve(RetrievalRequest request);

    /** A spread of opening passages from each document the user may read (for summary / overview requests). */
    List<RetrievedChunk> overview(UUID userId, UUID spaceId, UUID documentId, int limit);
}
