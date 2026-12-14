package com.knowsphere.rag;

import java.util.List;

public interface Reranker {
    /** Returns candidates sorted best-first, with {@code score} set to a relevance value in [0, 1]. */
    List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates);
}
