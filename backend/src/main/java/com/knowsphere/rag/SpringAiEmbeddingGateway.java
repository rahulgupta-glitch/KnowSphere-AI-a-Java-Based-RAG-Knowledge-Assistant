package com.knowsphere.rag;

import com.knowsphere.common.ExternalServiceException;
import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Spring AI embedding model (Gemini embeddings through the OpenAI-compatible endpoint). Timeouts/retries: see application.yml. */
@Service
@ConditionalOnProperty(name = "knowsphere.ai.provider", havingValue = "gemini", matchIfMissing = true)
public class SpringAiEmbeddingGateway implements EmbeddingGateway {
    private static final Logger log = LoggerFactory.getLogger(SpringAiEmbeddingGateway.class);
    private static final int MAX_CHARS = 8000;

    private final EmbeddingModel model;
    private final AppProperties props;
    private final String modelName;

    public SpringAiEmbeddingGateway(EmbeddingModel model, AppProperties props,
                                    @Value("${spring.ai.openai.embedding.options.model}") String modelName) {
        this.model = model;
        this.props = props;
        this.modelName = modelName;
    }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        List<float[]> out = new ArrayList<>(texts.size());
        int batch = Math.max(1, props.ingestion().embedBatchSize());
        int dims = props.ai().embeddingDimensions();
        for (int i = 0; i < texts.size(); i += batch) {
            List<String> part = texts.subList(i, Math.min(texts.size(), i + batch)).stream()
                    .map(t -> TextAnalysis.truncate(t, MAX_CHARS)).toList();
            List<float[]> vectors;
            try {
                vectors = model.embed(part);
            } catch (RuntimeException e) {
                log.error("Embedding provider call failed ({} texts)", part.size(), e);
                throw new ExternalServiceException("Embedding provider call failed", e);
            }
            if (vectors == null || vectors.size() != part.size()) {
                throw new ExternalServiceException("Embedding provider returned an unexpected number of vectors");
            }
            for (float[] v : vectors) {
                if (v == null || v.length != dims) {
                    throw new ExternalServiceException("Embedding dimension mismatch (expected " + dims + ")");
                }
                out.add(v);
            }
        }
        return out;
    }

    @Override
    public String modelName() { return modelName; }
}
