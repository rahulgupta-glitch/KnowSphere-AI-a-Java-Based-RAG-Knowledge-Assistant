package com.knowsphere.rag;

import java.util.regex.Pattern;

/**
 * Detects broad "what is in here?" requests (summaries, overviews, key points). These cannot be answered by
 * matching specific words, so they are served from a spread of passages instead of the relevance search.
 */
public final class OverviewIntent {
    private OverviewIntent() {}

    private static final Pattern PATTERN = Pattern.compile(
            "(?i)\\b(summari[sz]e|summary|summaries|overview|tl;?dr|key points|main points|main topics|"
                    + "topics (are |is )?(covered|discussed|included)|"
                    + "what is (this|the|these) (document|file|doc|space)s? about|"
                    + "what (do|does) (this|the|these) (document|file|doc)s? (say|cover|contain|include)|"
                    + "what('s| is) in (this|the|these) (document|file)s?)\\b");

    public static boolean matches(String question) {
        return question != null && question.length() <= 300 && PATTERN.matcher(question).find();
    }
}
