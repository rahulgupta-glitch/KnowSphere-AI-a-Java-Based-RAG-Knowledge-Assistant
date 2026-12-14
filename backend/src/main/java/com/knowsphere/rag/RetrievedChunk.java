package com.knowsphere.rag;

import java.util.UUID;

/** A chunk returned by retrieval. {@code score} is the current ranking score (RRF, then relevance after reranking). */
public record RetrievedChunk(UUID chunkId, UUID documentId, String documentName, Integer page, String section,
                             int chunkIndex, String content, double similarity, double score) {
    public RetrievedChunk withScore(double newScore) {
        return new RetrievedChunk(chunkId, documentId, documentName, page, section, chunkIndex, content, similarity, newScore);
    }
}
