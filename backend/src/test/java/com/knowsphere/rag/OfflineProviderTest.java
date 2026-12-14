package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.knowsphere.TestData;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks the offline provider pair AND the end-to-end retrieval gate on a tiny handbook. */
class OfflineProviderTest {
    private static final double OFFLINE_MIN_RELEVANCE = 0.22;
    private final OfflineEmbeddingGateway embeddings = new OfflineEmbeddingGateway(TestData.props("offline", OFFLINE_MIN_RELEVANCE));
    private final HeuristicReranker reranker = new HeuristicReranker();

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot;
    }

    private List<RetrievedChunk> rank(String query, List<RetrievedChunk> corpus) {
        float[] q = embeddings.embedQuery(query);
        List<RetrievedChunk> scored = new ArrayList<>();
        for (RetrievedChunk c : corpus) {
            double sim = cosine(q, embeddings.embedQuery(c.content()));
            scored.add(new RetrievedChunk(c.chunkId(), c.documentId(), c.documentName(), c.page(), c.section(), c.chunkIndex(), c.content(), sim, 0));
        }
        return reranker.rerank(query, scored);
    }

    private List<RetrievedChunk> corpus() {
        return List.of(
                TestData.chunk("handbook.txt", null, "Full-time employees receive 25 days of paid annual leave per calendar year. Unused leave can be carried over for three months.", 0),
                TestData.chunk("handbook.txt", null, "Employees may work remotely up to two days per week with manager approval. Equipment is provided by the company.", 0),
                TestData.chunk("handbook.txt", null, "Expense reports must be submitted within 30 days. Receipts are required for all purchases above 25 dollars.", 0));
    }

    @Test
    void vectorsAreNormalisedDeterministicAndRightSized() {
        float[] a = embeddings.embedQuery("annual leave policy");
        float[] b = embeddings.embedQuery("annual leave policy");
        assertEquals(768, a.length);
        assertEquals(1.0, cosine(a, a), 1e-5);
        assertEquals(1.0, cosine(a, b), 1e-5);
    }

    @Test
    void answerableQuestionsRankTheRightPassageFirstAndPassTheGate() {
        var ranked = rank("How many days of annual leave do employees get?", corpus());
        assertTrue(ranked.get(0).content().contains("annual leave"));
        assertTrue(ranked.get(0).score() >= OFFLINE_MIN_RELEVANCE, "score " + ranked.get(0).score());

        ranked = rank("Can I work from home remotely?", corpus());
        assertTrue(ranked.get(0).content().contains("remotely"), ranked.get(0).content());
    }

    @Test
    void unrelatedQuestionsFailTheGate() {
        for (String q : List.of("What is the capital of Mars?", "Who won the football world cup?", "How do I bake sourdough bread?")) {
            var ranked = rank(q, corpus());
            assertTrue(ranked.get(0).score() < OFFLINE_MIN_RELEVANCE, q + " scored " + ranked.get(0).score());
        }
    }

    @Test
    void extractiveAnswererCitesSourcesAndRefusesWhenNothingMatches() {
        PromptBuilder prompts = new PromptBuilder();
        OfflineLlmClient llm = new OfflineLlmClient();
        List<RetrievedChunk> evidence = corpus();
        String ok = llm.complete(prompts.systemPrompt(),
                prompts.userPrompt("How many days of annual leave do employees get?", List.of(), evidence)).text();
        assertTrue(ok.contains("[S1]"), ok);
        String no = llm.complete(prompts.systemPrompt(),
                prompts.userPrompt("What is the capital of Mars?", List.of(), evidence)).text();
        assertEquals("INSUFFICIENT_EVIDENCE", no);
    }
}
