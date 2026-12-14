package com.knowsphere.rag;

import java.util.List;

public record ChatAnswer(String text, String status, List<Citation> citations, Integer promptTokens, Integer completionTokens) {
    public static final String ANSWERED = "answered";
    public static final String INSUFFICIENT = "insufficient_evidence";
    public static final String INSUFFICIENT_TEXT =
            "I couldn't find enough evidence in this knowledge space to answer that reliably. "
                    + "Try rephrasing the question, or upload a document that covers the topic.";

    public static ChatAnswer insufficient() { return new ChatAnswer(INSUFFICIENT_TEXT, INSUFFICIENT, List.of(), null, null); }

    public static ChatAnswer insufficient(Integer pt, Integer ct) { return new ChatAnswer(INSUFFICIENT_TEXT, INSUFFICIENT, List.of(), pt, ct); }
}
