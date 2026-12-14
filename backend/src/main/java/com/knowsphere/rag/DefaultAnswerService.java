package com.knowsphere.rag;

import com.knowsphere.common.TextAnalysis;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Generates a grounded answer and validates it: no markers = no answer; unknown markers are stripped; leaks are blocked. */
@Service
public class DefaultAnswerService implements AnswerService {
    private static final Logger log = LoggerFactory.getLogger(DefaultAnswerService.class);

    private final LlmClient llm;
    private final PromptBuilder prompts;

    public DefaultAnswerService(LlmClient llm, PromptBuilder prompts) {
        this.llm = llm;
        this.prompts = prompts;
    }

    @Override
    public ChatAnswer answer(ChatRequest request, List<RetrievedChunk> evidence) {
        if (evidence.isEmpty()) return ChatAnswer.insufficient();
        LlmClient.LlmResult result = llm.complete(prompts.systemPrompt(),
                prompts.userPrompt(request.question(), request.history(), evidence));
        String text = result.text() == null ? "" : result.text().strip();
        Integer pt = result.promptTokens();
        Integer ct = result.completionTokens();

        if (text.contains(prompts.canary())) {
            log.warn("Model output contained the internal marker; response blocked");
            return ChatAnswer.insufficient(pt, ct);
        }
        if (text.isEmpty() || text.startsWith("INSUFFICIENT_EVIDENCE") || (text.length() < 120 && text.contains("INSUFFICIENT_EVIDENCE"))) {
            return ChatAnswer.insufficient(pt, ct);
        }
        CitationParser.Parsed parsed = CitationParser.parse(text, evidence.size());
        if (parsed.used().isEmpty() || parsed.text().isBlank()) {
            log.info("Model answer carried no valid citations; treated as insufficient evidence");
            return ChatAnswer.insufficient(pt, ct);
        }
        List<Citation> citations = new ArrayList<>();
        parsed.used().stream().sorted().forEach(n -> {
            RetrievedChunk c = evidence.get(n - 1);
            citations.add(new Citation("S" + n, c.documentId(), c.documentName(), c.page(), c.section(), c.chunkId(),
                    TextAnalysis.truncate(c.content().replaceAll("\\s+", " "), 240)));
        });
        return new ChatAnswer(parsed.text(), ChatAnswer.ANSWERED, citations, pt, ct);
    }
}
