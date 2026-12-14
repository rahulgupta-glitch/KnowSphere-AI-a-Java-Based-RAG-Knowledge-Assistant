package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.knowsphere.TestData;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeuristicRerankerTest {
    private final HeuristicReranker reranker = new HeuristicReranker();

    @Test
    void termCoverageBeatsRawSimilarity() {
        RetrievedChunk relevant = TestData.chunk("handbook.pdf", 4, "Employees receive 25 days of annual leave per year under the leave policy.", 0.50);
        RetrievedChunk noise = TestData.chunk("menu.pdf", 1, "The cafeteria opens at 8am and serves breakfast.", 0.55);
        List<RetrievedChunk> out = reranker.rerank("annual leave policy", List.of(noise, relevant));
        assertEquals(relevant.chunkId(), out.get(0).chunkId());
        assertTrue(out.get(0).score() >= 0.38, "relevant chunk should clear the default threshold: " + out.get(0).score());
        assertTrue(out.get(1).score() < 0.38, "noise should stay below the threshold: " + out.get(1).score());
        for (RetrievedChunk c : out) assertTrue(c.score() >= 0 && c.score() <= 1);
    }
}
