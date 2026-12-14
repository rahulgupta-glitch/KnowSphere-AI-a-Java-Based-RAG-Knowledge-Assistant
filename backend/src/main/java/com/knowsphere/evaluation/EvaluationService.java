package com.knowsphere.evaluation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowsphere.common.ApiException;
import com.knowsphere.common.RateLimiter;
import com.knowsphere.common.Stats;
import com.knowsphere.persistence.EvalRunRepository;
import com.knowsphere.persistence.EvalRunRepository.EvalRunRow;
import com.knowsphere.rag.AnswerService;
import com.knowsphere.rag.ChatAnswer;
import com.knowsphere.rag.ChatRequest;
import com.knowsphere.rag.Citation;
import com.knowsphere.rag.EmbeddingGateway;
import com.knowsphere.rag.EvidencePolicy;
import com.knowsphere.rag.RetrievalRequest;
import com.knowsphere.rag.RetrievalService;
import com.knowsphere.rag.RetrievedChunk;
import com.knowsphere.security.AccessService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Measures retrieval quality on a labelled benchmark. A retrieved chunk is "relevant" when it comes from the expected
 * document (if given) and contains at least one expected keyword (if given). Faithfulness is NOT measured automatically.
 */
@Service
public class EvaluationService {
    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    public record Question(String question, String expectedDocument, List<String> expectedKeywords, Boolean answerable) {
        boolean isAnswerable() { return answerable == null || answerable; }
    }
    public record Request(UUID spaceId, Integer k, Boolean generateAnswers, List<Question> questions) {}
    public record Report(UUID id, Map<String, Object> metrics) {}
    public record RunSummary(UUID id, UUID spaceId, int datasetSize, int k, Map<String, Object> metrics, java.time.Instant createdAt) {}

    private final RetrievalService retrieval;
    private final AnswerService answers;
    private final EvidencePolicy policy;
    private final AccessService access;
    private final EvalRunRepository runs;
    private final EmbeddingGateway embeddings;
    private final RateLimiter limiter;
    private final ObjectMapper mapper;

    public EvaluationService(RetrievalService retrieval, AnswerService answers, EvidencePolicy policy, AccessService access,
                             EvalRunRepository runs, EmbeddingGateway embeddings, RateLimiter limiter, ObjectMapper mapper) {
        this.retrieval = retrieval;
        this.answers = answers;
        this.policy = policy;
        this.access = access;
        this.runs = runs;
        this.embeddings = embeddings;
        this.limiter = limiter;
        this.mapper = mapper;
    }

    public Report run(UUID userId, Request req) {
        limiter.check("eval:" + userId, 6, Duration.ofHours(1));
        access.requireMember(req.spaceId(), userId);
        int k = req.k() == null ? 5 : Math.max(1, Math.min(20, req.k()));
        boolean generate = Boolean.TRUE.equals(req.generateAnswers());
        List<Question> questions = req.questions();
        if (questions == null || questions.isEmpty()) throw ApiException.badRequest("empty_dataset", "Provide at least one question.");
        if (questions.size() > (generate ? 25 : 100)) {
            throw ApiException.badRequest("dataset_too_large", "Use at most " + (generate ? 25 : 100) + " questions per run.");
        }
        for (Question q : questions) {
            boolean noKeywords = q.expectedKeywords() == null || q.expectedKeywords().isEmpty();
            boolean noDoc = q.expectedDocument() == null || q.expectedDocument().isBlank();
            if (q.question() == null || q.question().isBlank() || (q.isAnswerable() && noKeywords && noDoc)) {
                throw ApiException.badRequest("invalid_dataset", "Each answerable question needs expectedDocument and/or expectedKeywords.");
            }
        }

        int answerable = 0, unanswerable = 0, hits = 0, falseRefusals = 0, correctRefusals = 0, errors = 0;
        int generated = 0, citationOk = 0, keywordOk = 0;
        double mrr = 0, precision = 0;
        List<Long> latencies = new ArrayList<>();

        for (Question q : questions) {
            long t0 = System.nanoTime();
            try {
                List<RetrievedChunk> ranked = retrieval.retrieve(new RetrievalRequest(userId, req.spaceId(), q.question(), k));
                boolean sufficient = policy.isSufficient(ranked);
                if (q.isAnswerable()) {
                    answerable++;
                    int firstRelevant = 0, relevantCount = 0;
                    for (int i = 0; i < ranked.size(); i++) {
                        if (isRelevant(ranked.get(i), q)) {
                            relevantCount++;
                            if (firstRelevant == 0) firstRelevant = i + 1;
                        }
                    }
                    if (firstRelevant > 0) { hits++; mrr += 1.0 / firstRelevant; }
                    if (!ranked.isEmpty()) precision += relevantCount / (double) ranked.size();
                    if (!sufficient) falseRefusals++;
                    if (generate && sufficient) {
                        generated++;
                        ChatAnswer a = answers.answer(new ChatRequest(userId, req.spaceId(), null, q.question(), List.of()), policy.select(ranked));
                        if (ChatAnswer.ANSWERED.equals(a.status())) {
                            boolean allRelevant = !a.citations().isEmpty() && a.citations().stream().allMatch(c -> citedChunkRelevant(c, ranked, q));
                            if (allRelevant) citationOk++;
                            if (q.expectedKeywords() != null && q.expectedKeywords().stream()
                                    .anyMatch(kw -> a.text().toLowerCase(Locale.ROOT).contains(kw.toLowerCase(Locale.ROOT)))) keywordOk++;
                        }
                    }
                } else {
                    unanswerable++;
                    if (!sufficient) correctRefusals++;
                }
            } catch (RuntimeException e) {
                errors++;
                log.warn("Evaluation question failed: {}", e.getClass().getSimpleName());
            }
            latencies.add((System.nanoTime() - t0) / 1_000_000);
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("datasetSize", questions.size());
        m.put("answerableQuestions", answerable);
        m.put("unanswerableQuestions", unanswerable);
        m.put("k", k);
        m.put("recallAtK", ratio(hits, answerable));
        m.put("mrr", answerable == 0 ? null : round(mrr / answerable));
        m.put("precisionAtK", answerable == 0 ? null : round(precision / answerable));
        m.put("falseRefusalRate", ratio(falseRefusals, answerable));
        m.put("noAnswerAccuracy", ratio(correctRefusals, unanswerable));
        m.put("citationCorrectness", generate ? ratio(citationOk, generated) : null);
        m.put("answerKeywordMatch", generate ? ratio(keywordOk, generated) : null);
        m.put("errors", errors);
        m.put("latencyP50Ms", Stats.percentile(latencies, 50));
        m.put("latencyP95Ms", Stats.percentile(latencies, 95));
        m.put("answersGenerated", generate);
        m.put("minRelevanceThreshold", policy.minRelevance());
        m.put("embeddingModel", embeddings.modelName());
        m.put("notes", List.of(
                "Relevance is judged by expectedDocument and expectedKeywords; results depend on dataset quality.",
                "Faithfulness is not measured automatically; review a sample of answers manually.",
                "Latency covers retrieval" + (generate ? " and generation" : "") + " under single-user load."));

        String json;
        try {
            json = mapper.writeValueAsString(m);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        UUID id = runs.insert(userId, req.spaceId(), questions.size(), k, json);
        return new Report(id, m);
    }

    public List<RunSummary> history() {
        List<RunSummary> out = new ArrayList<>();
        for (EvalRunRow r : runs.recent(20)) {
            Map<String, Object> metrics;
            try {
                metrics = mapper.readValue(r.metricsJson(), new TypeReference<Map<String, Object>>() {});
            } catch (JsonProcessingException e) {
                metrics = Map.of();
            }
            out.add(new RunSummary(r.id(), r.spaceId(), r.datasetSize(), r.k(), metrics, r.createdAt()));
        }
        return out;
    }

    static boolean isRelevant(RetrievedChunk c, Question q) {
        boolean docOk = q.expectedDocument() == null || q.expectedDocument().isBlank()
                || q.expectedDocument().equalsIgnoreCase(c.documentName());
        boolean kwOk = q.expectedKeywords() == null || q.expectedKeywords().isEmpty()
                || q.expectedKeywords().stream().anyMatch(kw -> c.content().toLowerCase(Locale.ROOT).contains(kw.toLowerCase(Locale.ROOT)));
        return docOk && kwOk;
    }

    private static boolean citedChunkRelevant(Citation c, List<RetrievedChunk> ranked, Question q) {
        return ranked.stream().anyMatch(r -> r.chunkId().equals(c.chunkId()) && isRelevant(r, q));
    }

    private static Double ratio(int num, int den) { return den == 0 ? null : round(num / (double) den); }

    private static double round(double v) { return Math.round(v * 1000.0) / 1000.0; }
}
