package com.knowsphere.ingestion;

import com.knowsphere.common.Hashing;
import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Paragraph/sentence-aware chunking with overlap. Chunks never cross a page/section boundary, so page and
 * section metadata stay exact. Chunk ids are deterministic (document id + index) and exact duplicates are dropped.
 */
@Component
public class Chunker {
    private static final int MIN_CHARS = 20;
    private final int size;
    private final int overlap;

    public record TextChunk(UUID id, int index, Integer page, String section, String text, String hash) {}

    @Autowired
    public Chunker(AppProperties props) { this(props.ingestion().chunkSize(), props.ingestion().chunkOverlap()); }

    public Chunker(int size, int overlap) {
        if (size < 100 || overlap < 0 || overlap >= size) throw new IllegalArgumentException("Invalid chunk settings");
        this.size = size;
        this.overlap = overlap;
    }

    public List<TextChunk> chunk(UUID documentId, ParsedDocument doc) {
        List<TextChunk> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int index = 0;
        for (ParsedDocument.PageText page : doc.pages()) {
            for (String text : chunkText(page.text())) {
                if (text.length() < MIN_CHARS) continue;
                String hash = Hashing.sha256Hex(String.join(" ", TextAnalysis.tokens(text)));
                if (!seen.add(hash)) continue;              // exact duplicate passage inside the same document
                UUID id = UUID.nameUUIDFromBytes((documentId + ":" + index).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.add(new TextChunk(id, index++, page.page(), page.section(), text, hash));
            }
        }
        return out;
    }

    List<String> chunkText(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        boolean hasNew = false;
        for (String unit : units(text)) {
            if (buf.length() > 0 && buf.length() + 1 + unit.length() > size) {
                if (hasNew) out.add(buf.toString().strip());
                String tail = hasNew ? overlapTail(buf.toString()) : "";
                buf.setLength(0);
                hasNew = false;
                if (!tail.isEmpty() && tail.length() + 1 + unit.length() <= size) buf.append(tail);
            }
            if (buf.length() > 0) buf.append('\n');
            buf.append(unit);
            hasNew = true;
        }
        if (hasNew && buf.length() > 0) out.add(buf.toString().strip());
        return out;
    }

    /** Paragraphs, falling back to sentences, falling back to word-boundary splits; every unit is <= size. */
    private List<String> units(String text) {
        List<String> units = new ArrayList<>();
        for (String para : text.split("\\n{2,}")) {
            String p = para.replaceAll("\\s*\\n\\s*", " ").strip();
            if (p.isEmpty()) continue;
            if (p.length() <= size) { units.add(p); continue; }
            for (String sentence : p.split("(?<=[.!?])\\s+")) {
                String s = sentence.strip();
                while (s.length() > size) {
                    int cut = s.lastIndexOf(' ', size);
                    if (cut < size / 2) cut = size;
                    units.add(s.substring(0, cut).strip());
                    s = s.substring(cut).strip();
                }
                if (!s.isEmpty()) units.add(s);
            }
        }
        return units;
    }

    private String overlapTail(String s) {
        if (overlap == 0 || s.length() <= overlap) return "";
        String tail = s.substring(s.length() - overlap);
        int sp = tail.indexOf(' ');
        return sp >= 0 ? tail.substring(sp + 1).strip() : tail.strip();
    }
}
