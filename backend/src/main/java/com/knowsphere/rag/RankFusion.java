package com.knowsphere.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reciprocal Rank Fusion: merges ranked lists (vector, keyword) without needing comparable scores. */
public final class RankFusion {
    private RankFusion() {}

    public static List<RetrievedChunk> fuse(List<List<RetrievedChunk>> rankings, int k) {
        Map<UUID, RetrievedChunk> byId = new LinkedHashMap<>();
        Map<UUID, Double> scores = new LinkedHashMap<>();
        for (List<RetrievedChunk> ranking : rankings) {
            for (int rank = 0; rank < ranking.size(); rank++) {
                RetrievedChunk c = ranking.get(rank);
                byId.putIfAbsent(c.chunkId(), c);
                scores.merge(c.chunkId(), 1.0 / (k + rank + 1), Double::sum);
            }
        }
        List<RetrievedChunk> fused = new ArrayList<>(byId.size());
        byId.forEach((id, c) -> fused.add(c.withScore(scores.get(id))));
        fused.sort(Comparator.comparingDouble(RetrievedChunk::score).reversed());
        return fused;
    }
}
