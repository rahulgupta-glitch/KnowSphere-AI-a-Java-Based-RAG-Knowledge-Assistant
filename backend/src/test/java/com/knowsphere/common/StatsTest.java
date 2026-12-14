package com.knowsphere.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class StatsTest {
    @Test
    void nearestRankPercentile() {
        List<Long> v = List.of(10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L);
        assertEquals(50L, Stats.percentile(v, 50));
        assertEquals(100L, Stats.percentile(v, 95));
        assertEquals(0L, Stats.percentile(List.of(), 95));
        assertEquals(7L, Stats.percentile(List.of(7L), 95));
    }
}
