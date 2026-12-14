package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OverviewIntentTest {

    @Test
    void recognisesBroadRequests() {
        for (String q : new String[] {"Summarise this document", "summarize the files please", "Give me an overview of these documents",
                "What is this document about?", "What are the key points?", "What does the document cover?", "List the main topics",
                "What topics are covered?", "tl;dr", "What is in the files?"}) {
            assertTrue(OverviewIntent.matches(q), q);
        }
    }

    @Test
    void leavesSpecificQuestionsToRetrieval() {
        for (String q : new String[] {"How many days of annual leave do employees get?", "What is the notice period?",
                "Who approves expense reports above 25 dollars?", "Does the company offer a pension plan?"}) {
            assertFalse(OverviewIntent.matches(q), q);
        }
        assertFalse(OverviewIntent.matches("x".repeat(400) + " summary"));
        assertFalse(OverviewIntent.matches(null));
    }
}
