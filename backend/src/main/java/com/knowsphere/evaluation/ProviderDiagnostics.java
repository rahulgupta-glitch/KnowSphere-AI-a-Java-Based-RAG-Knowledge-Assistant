package com.knowsphere.evaluation;

import com.knowsphere.common.ErrorHints;
import com.knowsphere.config.AppProperties;
import com.knowsphere.rag.EmbeddingGateway;
import com.knowsphere.rag.LlmClient;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Live checks of everything the assistant depends on: database, pgvector, embedding model and chat model. */
@Service
public class ProviderDiagnostics {
    public record Check(String name, boolean ok, String detail, String hint, long latencyMs) {}
    public record Result(String provider, String chatModel, String embeddingModel, String endpointHost,
                         boolean allOk, List<Check> checks) {}

    private final EmbeddingGateway embeddings;
    private final LlmClient llm;
    private final AppProperties props;
    private final JdbcClient jdbc;
    private final String chatModel;
    private final String baseUrl;

    public ProviderDiagnostics(EmbeddingGateway embeddings, LlmClient llm, AppProperties props, JdbcClient jdbc,
                               @Value("${spring.ai.openai.chat.options.model:}") String chatModel,
                               @Value("${spring.ai.openai.base-url:}") String baseUrl) {
        this.embeddings = embeddings;
        this.llm = llm;
        this.props = props;
        this.jdbc = jdbc;
        this.chatModel = chatModel;
        this.baseUrl = baseUrl;
    }

    public Result run() {
        List<Check> checks = new ArrayList<>();
        checks.add(check("Database", () -> {
            jdbc.sql("SELECT 1").query(Integer.class).single();
            return "connected";
        }));
        checks.add(check("pgvector extension", () -> "version " + jdbc.sql("SELECT extversion FROM pg_extension WHERE extname = 'vector'")
                .query(String.class).single()));
        checks.add(check("Embedding model", () -> {
            float[] v = embeddings.embedQuery("connectivity check");
            if (v.length != props.ai().embeddingDimensions()) {
                throw new IllegalStateException("returned " + v.length + " dimensions, expected " + props.ai().embeddingDimensions());
            }
            return embeddings.modelName() + " returned " + v.length + " dimensions";
        }));
        checks.add(check("Chat model", () -> {
            if (llm.isOffline()) return "offline provider (no network call)";
            String text = llm.complete("You are a connectivity probe. Reply with the single word OK.", "ping").text();
            if (text == null || text.isBlank()) throw new IllegalStateException("the model returned an empty reply");
            return "replied: " + com.knowsphere.common.TextAnalysis.truncate(text.strip(), 40);
        }));
        boolean allOk = checks.stream().allMatch(Check::ok);
        return new Result(props.ai().provider(), chatModel, embeddings.modelName(), host(), allOk, checks);
    }

    private Check check(String name, Callable<String> body) {
        long t0 = System.nanoTime();
        try {
            String detail = body.call();
            return new Check(name, true, detail, null, (System.nanoTime() - t0) / 1_000_000);
        } catch (Exception e) {
            String detail = ErrorHints.summarize(e);
            return new Check(name, false, detail, ErrorHints.hint(detail), (System.nanoTime() - t0) / 1_000_000);
        }
    }

    private String host() {
        try {
            return baseUrl == null || baseUrl.isBlank() ? "" : URI.create(baseUrl).getHost();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
