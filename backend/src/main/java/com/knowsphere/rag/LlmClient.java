package com.knowsphere.rag;

/** Provider-neutral text generation. Keep prompts in PromptBuilder; implementations only transport them. */
public interface LlmClient {
    record LlmResult(String text, Integer promptTokens, Integer completionTokens) {}

    LlmResult complete(String systemPrompt, String userPrompt);

    boolean isOffline();
}
