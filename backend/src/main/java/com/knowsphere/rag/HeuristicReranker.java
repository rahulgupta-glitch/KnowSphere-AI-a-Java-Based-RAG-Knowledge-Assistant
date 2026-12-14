package com.knowsphere.rag;

import com.knowsphere.common.TextAnalysis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Transparent reranker: blends semantic similarity with query-term coverage and an exact-phrase bonus.
 * relevance = 0.5*similarity + 0.4*coverage + 0.1*phrase. The result is a calibrated [0,1] score that the
 * evidence policy uses to decide whether there is enough support to answer at all.
 */
@Component
public class HeuristicReranker implements Reranker {

    @Override
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates) {
        Set<String> queryTerms = TextAnalysis.contentTerms(query);
        List<String> queryTokens = TextAnalysis.tokens(query).stream().filter(t -> t.length() >= 3).toList();
        List<RetrievedChunk> out = new ArrayList<>(candidates.size());
        for (RetrievedChunk c : candidates) {
            Set<String> chunkTerms = TextAnalysis.contentTerms(c.content());
            double coverage = queryTerms.isEmpty() ? 0 : queryTerms.stream().filter(chunkTerms::contains).count() / (double) queryTerms.size();
            String haystack = " " + String.join(" ", TextAnalysis.tokens(c.content())) + " ";
            boolean phrase = false;
            for (int i = 0; i + 1 < queryTokens.size() && !phrase; i++) {
                phrase = haystack.contains(" " + queryTokens.get(i) + " " + queryTokens.get(i + 1) + " ");
            }
            double sim = Math.max(0, Math.min(1, c.similarity()));
            double relevance = 0.5 * sim + 0.4 * coverage + (phrase ? 0.1 : 0);
            out.add(c.withScore(Math.min(1.0, relevance)));
        }
        out.sort(Comparator.comparingDouble(RetrievedChunk::score).reversed());
        return out;
    }
}
