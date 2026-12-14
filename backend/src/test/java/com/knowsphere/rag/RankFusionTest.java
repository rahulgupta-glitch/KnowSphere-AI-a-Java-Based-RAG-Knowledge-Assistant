package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.knowsphere.TestData;
import java.util.List;
import org.junit.jupiter.api.Test;

class RankFusionTest {

    @Test
    void fusesTwoRankingsAndDeduplicates() {
        RetrievedChunk a = TestData.chunk("d", 1, "a", 0.5);
        RetrievedChunk b = TestData.chunk("d", 2, "b", 0.5);
        RetrievedChunk c = TestData.chunk("d", 3, "c", 0.5);
        List<RetrievedChunk> fused = RankFusion.fuse(List.of(List.of(a, b, c), List.of(c, a)), 60);
        assertEquals(3, fused.size());
        assertEquals(a.chunkId(), fused.get(0).chunkId());
        assertEquals(c.chunkId(), fused.get(1).chunkId());
        assertEquals(b.chunkId(), fused.get(2).chunkId());
    }

    @Test
    void emptyInputGivesEmptyOutput() {
        assertEquals(0, RankFusion.fuse(List.of(List.of(), List.of()), 60).size());
    }
}
