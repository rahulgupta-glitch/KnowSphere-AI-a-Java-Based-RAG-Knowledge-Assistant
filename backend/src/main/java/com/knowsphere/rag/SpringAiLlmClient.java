package com.knowsphere.rag;

import com.knowsphere.common.ErrorHints;
import com.knowsphere.common.ExternalServiceException;
import com.knowsphere.config.AppProperties;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Gemini chat model through Spring AI. Prompt text is never logged (it contains document content).
 * If the main model runs out of quota (or is retired), the optional fallback models are tried in order, and a model
 * that just failed is skipped for a few minutes so users are not delayed by repeated failures.
 */
@Service
@ConditionalOnProperty(name = "knowsphere.ai.provider", havingValue = "gemini", matchIfMissing = true)
public class SpringAiLlmClient implements LlmClient {
    private static final Logger log = LoggerFactory.getLogger(SpringAiLlmClient.class);
    private static final long COOLDOWN_MS = 10 * 60_000L;
    private static final String PRIMARY = "primary";

    private final ChatModel chatModel;
    private final List<String> fallbackModels;
    private final ConcurrentHashMap<String, Long> cooldownUntil = new ConcurrentHashMap<>();

    public SpringAiLlmClient(ChatModel chatModel, AppProperties props) {
        this.chatModel = chatModel;
        List<String> configured = props.ai().fallbackModels();
        this.fallbackModels = configured == null ? List.of()
                : configured.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    private boolean cooling(String key) {
        Long until = cooldownUntil.get(key);
        return until != null && until > System.currentTimeMillis();
    }

    @Override
    public LlmResult complete(String systemPrompt, String userPrompt) {
        List<Message> messages = List.of(new SystemMessage(systemPrompt), new UserMessage(userPrompt));
        RuntimeException last = null;
        for (int i = 0; i <= fallbackModels.size(); i++) {
            String model = i == 0 ? null : fallbackModels.get(i - 1);      // null = the configured main model
            String key = model == null ? PRIMARY : model;
            boolean lastCandidate = i == fallbackModels.size();
            if (cooling(key) && !lastCandidate) continue;
            try {
                Prompt prompt = model == null ? new Prompt(messages)
                        : new Prompt(messages, OpenAiChatOptions.builder().model(model).build());
                ChatResponse response = chatModel.call(prompt);
                String text = (response == null || response.getResult() == null) ? "" : response.getResult().getOutput().getText();
                Number pt = null;
                Number ct = null;
                if (response != null && response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                    pt = response.getMetadata().getUsage().getPromptTokens();
                    ct = response.getMetadata().getUsage().getCompletionTokens();
                }
                return new LlmResult(text == null ? "" : text, pt == null ? null : pt.intValue(), ct == null ? null : ct.intValue());
            } catch (RuntimeException e) {
                last = e;
                if (!lastCandidate && ErrorHints.isFallbackWorthy(e)) {
                    cooldownUntil.put(key, System.currentTimeMillis() + COOLDOWN_MS);
                    log.warn("Chat model '{}' is out of quota or unavailable; trying the next configured model", key);
                    continue;
                }
                break;
            }
        }
        log.error("LLM provider call failed", last);
        throw new ExternalServiceException("LLM provider call failed", last);
    }

    @Override
    public boolean isOffline() { return false; }
}
