package com.knowsphere.rag;

import com.knowsphere.config.AppProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Decides whether retrieved evidence is strong enough to answer, and which chunks go into the prompt. */
@Component
public class EvidencePolicy {
    private final AppProperties props;

    public EvidencePolicy(AppProperties props) { this.props = props; }

    public double minRelevance() { return props.rag().minRelevance(); }

    /** Evidence is sufficient only if the best (reranked) chunk clears the relevance threshold. */
    public boolean isSufficient(List<RetrievedChunk> ranked) {
        return !ranked.isEmpty() && ranked.get(0).score() >= minRelevance();
    }

    /** Keeps reasonably relevant chunks within the context-size budget. */
    public List<RetrievedChunk> select(List<RetrievedChunk> ranked) {
        double floor = minRelevance() * 0.75;
        int budget = props.rag().maxContextChars();
        List<RetrievedChunk> out = new ArrayList<>();
        int used = 0;
        for (RetrievedChunk c : ranked) {
            if (c.score() < floor) continue;
            if (!out.isEmpty() && used + c.content().length() > budget) break;
            out.add(c);
            used += c.content().length();
        }
        return out;
    }
}
