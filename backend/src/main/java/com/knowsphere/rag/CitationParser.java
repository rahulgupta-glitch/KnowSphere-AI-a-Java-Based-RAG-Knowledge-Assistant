package com.knowsphere.rag;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts and validates [S#] markers: markers pointing at sources that were not supplied are removed. */
public final class CitationParser {
    private CitationParser() {}

    public record Parsed(String text, Set<Integer> used) {}

    private static final Pattern GROUP = Pattern.compile("\\[\\s*(S\\d{1,2}(?:\\s*[,;]\\s*S\\d{1,2})*)\\s*]");
    private static final Pattern ONE = Pattern.compile("S(\\d{1,2})");

    public static Parsed parse(String text, int sourceCount) {
        Set<Integer> used = new LinkedHashSet<>();
        Matcher m = GROUP.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            StringBuilder valid = new StringBuilder();
            Matcher one = ONE.matcher(m.group(1));
            while (one.find()) {
                int n = Integer.parseInt(one.group(1));
                if (n >= 1 && n <= sourceCount) {
                    used.add(n);
                    valid.append("[S").append(n).append(']');
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(valid.toString()));
        }
        m.appendTail(out);
        return new Parsed(out.toString().replaceAll("[ \\t]{2,}", " ").strip(), used);
    }
}
