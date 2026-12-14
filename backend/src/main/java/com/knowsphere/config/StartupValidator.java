package com.knowsphere.config;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Fail fast on unsafe or inconsistent configuration instead of failing later in production. */
@Component
public class StartupValidator {
    private static final Logger log = LoggerFactory.getLogger(StartupValidator.class);
    private final AppProperties props;
    private final String apiKey;
    private final int springAiDimensions;

    public StartupValidator(AppProperties props,
                            @Value("${spring.ai.openai.api-key:}") String apiKey,
                            @Value("${spring.ai.openai.embedding.options.dimensions:0}") int springAiDimensions) {
        this.props = props;
        this.apiKey = apiKey;
        this.springAiDimensions = springAiDimensions;
    }

    @PostConstruct
    void validate() {
        String secret = props.security().jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set to at least 32 characters (e.g. `openssl rand -base64 48`).");
        }
        if (secret.toLowerCase().contains("replace_me") || secret.toLowerCase().contains("changeme")) {
            throw new IllegalStateException("JWT_SECRET still has its placeholder value. Generate a real one: `openssl rand -base64 48`.");
        }
        if (props.ingestion().chunkOverlap() >= props.ingestion().chunkSize()) {
            throw new IllegalStateException("knowsphere.ingestion.chunk-overlap must be smaller than chunk-size.");
        }
        if (!props.ai().offline()) {
            if (springAiDimensions != props.ai().embeddingDimensions()) {
                throw new IllegalStateException("Embedding dimensions mismatch: spring.ai.openai.embedding.options.dimensions="
                        + springAiDimensions + " but knowsphere.ai.embedding-dimensions=" + props.ai().embeddingDimensions()
                        + " (the database column is vector(768)).");
            }
            if (apiKey != null && apiKey.startsWith("AQ.")) {
                log.warn("LLM_API_KEY starts with 'AQ.' (a Vertex AI key). The default endpoint expects a Google AI Studio key ('AIza...'). "
                        + "Create one at aistudio.google.com/apikey, or set LLM_BASE_URL for your provider. See Admin > System check.");
            }
            if (apiKey == null || apiKey.isBlank() || apiKey.equals("offline-placeholder")) {
                log.warn("AI_PROVIDER=gemini but LLM_API_KEY is not set: model calls will fail. Set LLM_API_KEY or AI_PROVIDER=offline.");
            }
        } else {
            log.warn("AI_PROVIDER=offline: using deterministic local embeddings and extractive answers (demo/test mode only).");
        }
    }
}
