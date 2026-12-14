package com.knowsphere.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Stats {
    private Stats() {}

    /** Nearest-rank percentile (p in 1..100); returns 0 for an empty list. */
    public static long percentile(List<Long> values, int p) {
        if (values.isEmpty()) return 0;
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int rank = (int) Math.ceil(p / 100.0 * sorted.size());
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, rank - 1)));
    }
}
