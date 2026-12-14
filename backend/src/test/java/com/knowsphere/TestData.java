package com.knowsphere;

import com.knowsphere.config.AppProperties;
import com.knowsphere.rag.RetrievedChunk;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Shared fixtures for unit tests. */
public final class TestData {
    private TestData() {}

    public static AppProperties props(String provider, double minRelevance) {
        return new AppProperties(
                new AppProperties.Ai(provider, 768, List.of()),
                new AppProperties.Security("test-secret-test-secret-test-secret-123", Duration.ofHours(1), List.of("http://localhost:5173"), "", ""),
                new AppProperties.Storage("./target/test-uploads", 20_971_520),
                new AppProperties.Ingestion(900, 150, 16, 2000, 500, 2, 100),
                new AppProperties.Rag(6, 24, minRelevance, 2000, 12000, 6, true),
                new AppProperties.RateLimit(10, 20, 10, 5),
                new AppProperties.Support("support@example.com", "", false));
    }

    public static RetrievedChunk chunk(String doc, Integer page, String content, double similarity) {
        return new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), doc, page, null, 0, content, similarity, 0.0);
    }
}
