package com.knowsphere.common;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared tokenisation, light stemming and text hygiene used by chunking, retrieval, reranking and prompts. */
public final class TextAnalysis {
    private TextAnalysis() {}

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "at", "by", "for", "with", "about",
            "as", "is", "are", "was", "were", "be", "been", "being", "do", "does", "did", "have", "has", "had",
            "what", "which", "who", "whom", "whose", "when", "where", "why", "how", "can", "could", "should", "would",
            "will", "shall", "may", "might", "must", "this", "that", "these", "those", "it", "its", "i", "me", "my",
            "we", "our", "you", "your", "they", "their", "he", "she", "his", "her", "from", "into", "than", "then",
            "there", "here", "any", "all", "some", "not", "no", "so", "up", "out", "per", "tell", "please", "give");

    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) out.add(m.group());
        return out;
    }

    /** Lowercased, stopword-free, crudely stemmed distinct terms, in order of appearance. */
    public static Set<String> contentTerms(String text) {
        Set<String> out = new LinkedHashSet<>();
        for (String t : tokens(text)) {
            if (t.length() < 2 || STOPWORDS.contains(t)) continue;
            out.add(stem(t));
        }
        return out;
    }

    /** Lowercased, stopword-free, unstemmed words (length >= 3), max n; safe to pass to to_tsquery. */
    public static List<String> searchWords(String text, int max) {
        Set<String> out = new LinkedHashSet<>();
        for (String t : tokens(text)) {
            if (t.length() >= 3 && !STOPWORDS.contains(t)) out.add(t);
            if (out.size() >= max) break;
        }
        return new ArrayList<>(out);
    }

    public static String stem(String w) {
        String s = w;
        if (s.length() > 4 && s.endsWith("ies")) s = s.substring(0, s.length() - 3) + "y";
        else if (s.length() > 5 && s.endsWith("ing")) s = s.substring(0, s.length() - 3);
        else if (s.length() > 4 && s.endsWith("ed")) s = s.substring(0, s.length() - 2);
        else if (s.length() > 3 && s.endsWith("s") && !s.endsWith("ss")) s = s.substring(0, s.length() - 1);
        if (s.length() > 4 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Normalises extracted text: unify newlines, drop control chars/NULs, collapse runs of whitespace. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        s = CONTROL.matcher(s).replaceAll(" ");
        s = s.replace('\t', ' ');
        s = s.replaceAll("[ ]{2,}", " ");
        s = s.replaceAll(" ?\n ?", "\n");
        s = s.replaceAll("\n{3,}", "\n\n");
        return s.strip();
    }

    public static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 1)).stripTrailing() + "…";
    }

    /** Neutralises markup so untrusted text cannot close or forge the XML-like blocks used in prompts. */
    public static String defang(String s) {
        return s == null ? "" : s.replace('<', '‹').replace('>', '›');
    }

    /** Strips path parts and control characters from a client-supplied file name. */
    public static String safeFileName(String name) {
        String n = name == null ? "" : name;
        n = n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
        n = CONTROL.matcher(n).replaceAll("").replaceAll("[\\n\\t<>:\"|?*]", "_").strip();
        if (n.isEmpty()) n = "document";
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    /** Removes CR/LF so a value can be used safely in e-mail headers. */
    public static String singleLine(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n]+", " ").strip();
    }
}
