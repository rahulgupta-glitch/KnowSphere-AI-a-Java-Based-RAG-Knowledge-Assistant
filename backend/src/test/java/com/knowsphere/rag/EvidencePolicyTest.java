package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.knowsphere.TestData;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvidencePolicyTest {
    private final EvidencePolicy policy = new EvidencePolicy(TestData.props("gemini", 0.40));

    private static RetrievedChunk scored(double s, String text) { return TestData.chunk("d.pdf", 1, text, 0.5).withScore(s); }

    @Test
    void sufficientOnlyWhenTopChunkClearsThreshold() {
        assertFalse(policy.isSufficient(List.of()));
        assertFalse(policy.isSufficient(List.of(scored(0.39, "x"))));
        assertTrue(policy.isSufficient(List.of(scored(0.41, "x"))));
    }

    @Test
    void selectDropsWeakChunks() {
        List<RetrievedChunk> kept = policy.select(List.of(scored(0.8, "a"), scored(0.35, "b"), scored(0.2, "c")));
        assertEquals(2, kept.size());      // floor = 0.75 * 0.40 = 0.30
    }

    @Test
    void selectRespectsContextBudget() {
        String big = "x".repeat(7000);
        assertEquals(1, policy.select(List.of(scored(0.9, big), scored(0.8, big))).size());
    }
}
