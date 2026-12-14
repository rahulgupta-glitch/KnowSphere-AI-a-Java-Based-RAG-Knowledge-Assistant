package com.knowsphere.rag;

import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Deterministic feature-hashing embeddings (no network). For demos, CI and tests only:
 * it captures word overlap, not meaning, so production should use the Gemini provider.
 */
@Service
@ConditionalOnProperty(name = "knowsphere.ai.provider", havingValue = "offline")
public class OfflineEmbeddingGateway implements EmbeddingGateway {
    private final int dims;

    public OfflineEmbeddingGateway(AppProperties props) { this.dims = props.ai().embeddingDimensions(); }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        List<float[]> out = new ArrayList<>(texts.size());
        for (String t : texts) out.add(embed(t));
        return out;
    }

    float[] embed(String text) {
        float[] v = new float[dims];
        List<String> terms = new ArrayList<>(TextAnalysis.contentTerms(text));
        for (String term : terms) add(v, term, 1.0f);
        for (int i = 0; i + 1 < terms.size(); i++) add(v, terms.get(i) + " " + terms.get(i + 1), 0.5f);
        double norm = 0;
        for (float f : v) norm += f * f;
        norm = Math.sqrt(norm);
        if (norm == 0) { v[0] = 1f; return v; }
        for (int i = 0; i < v.length; i++) v[i] = (float) (v[i] / norm);
        return v;
    }

    private void add(float[] v, String feature, float weight) {
        int h = fnv1a(feature);
        int idx = Math.floorMod(h, dims);
        float sign = ((h >>> 16) & 1) == 0 ? 1f : -1f;
        v[idx] += sign * weight;
    }

    private static int fnv1a(String s) {
        int h = 0x811c9dc5;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) { h ^= (b & 0xff); h *= 0x01000193; }
        return h;
    }

    @Override
    public String modelName() { return "offline-hash-" + dims; }
}
