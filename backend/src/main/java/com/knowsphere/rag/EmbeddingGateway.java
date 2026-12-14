package com.knowsphere.rag;

import java.util.List;

/** Provider-neutral embedding API. Changing the embedding model requires re-indexing existing documents. */
public interface EmbeddingGateway {
    List<float[]> embedAll(List<String> texts);

    default float[] embedQuery(String text) { return embedAll(List.of(text)).get(0); }

    String modelName();
}
