package com.knowsphere.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the "knowsphere.*" settings. All values come from application.yml / environment variables. */
@ConfigurationProperties(prefix = "knowsphere")
public record AppProperties(Ai ai, Security security, Storage storage, Ingestion ingestion, Rag rag,
                            RateLimit rateLimit, Support support) {

    public record Ai(String provider, int embeddingDimensions, List<String> fallbackModels) {
        public boolean offline() { return "offline".equalsIgnoreCase(provider); }
    }
    public record Security(String jwtSecret, Duration jwtTtl, List<String> corsAllowedOrigins,
                           String adminEmail, String adminPassword) {}
    public record Storage(String dir, long maxFileBytes) {}
    public record Ingestion(int chunkSize, int chunkOverlap, int embedBatchSize, int maxChunksPerDocument,
                            int maxPdfPages, int workers, int queueCapacity) {}
    public record Rag(int topK, int candidatePool, double minRelevance, int maxQuestionChars,
                      int maxContextChars, int historyTurns, boolean rewriteWithLlm) {}
    public record RateLimit(int loginPerMinute, int chatPerMinute, int uploadPerMinute, int supportPerHour) {}
    public record Support(String email, String from, boolean mailEnabled) {}
}
