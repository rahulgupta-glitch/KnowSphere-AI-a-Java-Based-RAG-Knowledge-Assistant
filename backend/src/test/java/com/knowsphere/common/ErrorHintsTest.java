package com.knowsphere.common;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ErrorHintsTest {

    @Test
    void secretsNeverAppearInDiagnostics() {
        Exception e = new RuntimeException("HTTP 400 for https://x.example/v1?key=AIzaSyA1234567890abcdefghijk&alt=json",
                new IllegalStateException("Authorization: Bearer AQ.Ab8RN6Jabcdefghijklmnop failed"));
        String s = ErrorHints.summarize(e);
        assertFalse(s.contains("AIzaSy"), s);
        assertFalse(s.contains("AQ.Ab8"), s);
        assertFalse(s.contains("Ab8RN6J"), s);
        assertTrue(s.contains("redacted"), s);
    }

    @Test
    void hintsPointToTheLikelyCause() {
        assertTrue(ErrorHints.hint("HTTP 401 - API keys are not supported by this API").contains("LLM_API_KEY"));
        assertTrue(ErrorHints.hint("404 NOT_FOUND models/gemini-9 is not found").contains("LLM_MODEL"));
        assertTrue(ErrorHints.hint("429 RESOURCE_EXHAUSTED quota").contains("quota"));
        assertTrue(ErrorHints.hint("I/O error on POST request: connection refused").contains("internet"));
        assertTrue(ErrorHints.hint("something odd").contains("docker compose logs"));
    }

    @Test
    void causeChainIsFlattenedAndTruncated() {
        Exception e = new RuntimeException("outer", new RuntimeException("inner cause"));
        assertTrue(ErrorHints.summarize(e).contains("outer | inner cause"));
        assertTrue(ErrorHints.summarize(new RuntimeException("y".repeat(2000))).length() <= 400);
    }

    @Test
    void userMessagesNameTheKindOfProblemWithoutProviderDetails() {
        assertTrue(ErrorHints.userMessage(new RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota exceeded for key=AIzaSyA1234567890abcdefghijk")).contains("usage limit"));
        assertTrue(ErrorHints.userMessage(new RuntimeException("HTTP 503 UNAVAILABLE: The model is overloaded")).contains("busy"));
        assertTrue(ErrorHints.userMessage(new RuntimeException("HTTP 403 API key not valid")).contains("System check"));
        assertTrue(ErrorHints.userMessage(new RuntimeException("HTTP 404 model is no longer available to new users")).contains("model is not available"));
        assertTrue(ErrorHints.userMessage(new RuntimeException("weird")).contains("temporarily unavailable"));
        assertFalse(ErrorHints.userMessage(new RuntimeException("429 key=AIzaSyA1234567890abcdefghijk")).contains("AIza"));
    }

    @Test
    void fallbackIsTriggeredByQuotaOrRetiredModelsOnly() {
        assertTrue(ErrorHints.isFallbackWorthy(new RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota exceeded")));
        assertTrue(ErrorHints.isFallbackWorthy(new RuntimeException("HTTP 404 - model is no longer available to new users")));
        assertFalse(ErrorHints.isFallbackWorthy(new RuntimeException("HTTP 403 API key not valid")));
        assertFalse(ErrorHints.isFallbackWorthy(new RuntimeException("I/O error: connection refused")));
        assertTrue(ErrorHints.isQuota(new RuntimeException("x", new RuntimeException("429 Too Many Requests"))));
    }
}
