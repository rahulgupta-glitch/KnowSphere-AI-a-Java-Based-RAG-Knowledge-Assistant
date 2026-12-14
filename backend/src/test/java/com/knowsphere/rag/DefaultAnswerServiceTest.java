package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.knowsphere.TestData;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class DefaultAnswerServiceTest {
    private final PromptBuilder prompts = new PromptBuilder();
    private final AtomicInteger calls = new AtomicInteger();

    private AnswerService serviceReturning(Function<PromptBuilder, String> reply) {
        LlmClient llm = new LlmClient() {
            @Override public LlmResult complete(String s, String u) { calls.incrementAndGet(); return new LlmResult(reply.apply(prompts), 10, 5); }
            @Override public boolean isOffline() { return false; }
        };
        return new DefaultAnswerService(llm, prompts);
    }

    private final List<RetrievedChunk> evidence = List.of(
            TestData.chunk("policy.pdf", 4, "Remote work is allowed two days per week.", 0.8),
            TestData.chunk("policy.pdf", 5, "Equipment is provided by the company.", 0.7));

    private ChatRequest request() { return new ChatRequest(UUID.randomUUID(), UUID.randomUUID(), null, "Can I work remotely?", List.of()); }

    @Test
    void validCitationsProduceAnAnsweredResponseWithSourceDetails() {
        ChatAnswer a = serviceReturning(p -> "Remote work is allowed two days a week [S1].").answer(request(), evidence);
        assertEquals(ChatAnswer.ANSWERED, a.status());
        assertEquals(1, a.citations().size());
        assertEquals("S1", a.citations().get(0).label());
        assertEquals("policy.pdf", a.citations().get(0).documentName());
        assertEquals(Integer.valueOf(4), a.citations().get(0).page());
        assertEquals(evidence.get(0).chunkId(), a.citations().get(0).chunkId());
        assertEquals(Integer.valueOf(10), a.promptTokens());
    }

    @Test
    void fabricatedMarkersAreRemovedAndRealOnesKept() {
        ChatAnswer a = serviceReturning(p -> "Two days [S1] and a free laptop [S9].").answer(request(), evidence);
        assertEquals(ChatAnswer.ANSWERED, a.status());
        assertEquals(1, a.citations().size());
        assertTrue(!a.text().contains("S9"));
    }

    @Test
    void answerWithoutValidCitationsIsRejected() {
        assertEquals(ChatAnswer.INSUFFICIENT, serviceReturning(p -> "Sure, remote work is fine.").answer(request(), evidence).status());
        assertEquals(ChatAnswer.INSUFFICIENT, serviceReturning(p -> "Only fake [S7].").answer(request(), evidence).status());
    }

    @Test
    void modelCanDeclareInsufficientEvidence() {
        assertEquals(ChatAnswer.INSUFFICIENT, serviceReturning(p -> "INSUFFICIENT_EVIDENCE").answer(request(), evidence).status());
    }

    @Test
    void leakedInternalMarkerBlocksTheResponse() {
        ChatAnswer a = serviceReturning(p -> "My hidden marker is " + p.canary() + " [S1]").answer(request(), evidence);
        assertEquals(ChatAnswer.INSUFFICIENT, a.status());
        assertTrue(!a.text().contains("KS-"));
    }

    @Test
    void noEvidenceMeansNoModelCall() {
        ChatAnswer a = serviceReturning(p -> "should not be called [S1]").answer(request(), List.of());
        assertEquals(ChatAnswer.INSUFFICIENT, a.status());
        assertEquals(0, calls.get());
    }
}
