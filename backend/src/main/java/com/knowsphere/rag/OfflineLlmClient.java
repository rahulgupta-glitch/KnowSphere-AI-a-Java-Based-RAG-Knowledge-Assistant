package com.knowsphere.rag;

import com.knowsphere.common.TextAnalysis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Extractive "answerer" for demos/tests: quotes the best-matching sentences from the supplied sources with [S#] markers. */
@Service
@ConditionalOnProperty(name = "knowsphere.ai.provider", havingValue = "offline")
public class OfflineLlmClient implements LlmClient {
    private static final Pattern SOURCE = Pattern.compile("<source id=\"S(\\d+)\"[^>]*>(.*?)</source>", Pattern.DOTALL);
    private static final Pattern QUESTION = Pattern.compile("<question>(.*?)</question>", Pattern.DOTALL);

    private record Scored(int source, String sentence, int score) {}

    @Override
    public LlmResult complete(String systemPrompt, String userPrompt) {
        Matcher qm = QUESTION.matcher(userPrompt);
        Set<String> terms = qm.find() ? TextAnalysis.contentTerms(qm.group(1)) : Set.of();
        if (terms.isEmpty()) return new LlmResult("INSUFFICIENT_EVIDENCE", null, null);
        List<Scored> scored = new ArrayList<>();
        Matcher sm = SOURCE.matcher(userPrompt);
        while (sm.find()) {
            int idx = Integer.parseInt(sm.group(1));
            for (String sentence : sm.group(2).split("(?<=[.!?])\\s+|\\n+")) {
                String s = sentence.strip();
                if (s.length() < 15) continue;
                Set<String> st = TextAnalysis.contentTerms(s);
                int hits = (int) terms.stream().filter(st::contains).count();
                scored.add(new Scored(idx, s, hits));
            }
        }
        int needed = Math.max(1, (int) Math.ceil(terms.size() * 0.4));
        List<Scored> best = scored.stream().filter(x -> x.score() >= needed)
                .sorted(Comparator.comparingInt(Scored::score).reversed()).limit(2).toList();
        if (best.isEmpty()) return new LlmResult("INSUFFICIENT_EVIDENCE", null, null);
        StringBuilder sb = new StringBuilder();
        for (Scored b : best) sb.append(b.sentence()).append(" [S").append(b.source()).append("] ");
        return new LlmResult(sb.toString().strip(), null, null);
    }

    @Override
    public boolean isOffline() { return true; }
}
