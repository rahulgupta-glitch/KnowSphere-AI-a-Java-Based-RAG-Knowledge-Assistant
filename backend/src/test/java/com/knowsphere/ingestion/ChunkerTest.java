package com.knowsphere.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ChunkerTest {
    private final Chunker chunker = new Chunker(200, 40);

    @Test
    void splitsLongTextWithinSizeAndOverlaps() {
        String text = IntStream.range(0, 40).mapToObj(i -> "Sentence number " + i + " talks about policy details.")
                .collect(Collectors.joining(" "));
        List<String> parts = chunker.chunkText(text);
        assertTrue(parts.size() > 3, "expected several chunks, got " + parts.size());
        for (String p : parts) assertTrue(p.length() <= 200, "chunk too long: " + p.length());
        String[] firstWordsOfSecond = parts.get(1).split("\\s+");
        String probe = firstWordsOfSecond[0] + " " + firstWordsOfSecond[1];
        assertTrue(parts.get(0).replaceAll("\\s+", " ").contains(probe), "second chunk should start inside the first (overlap)");
    }

    @Test
    void hardSplitsTextWithoutPunctuation() {
        List<String> parts = chunker.chunkText("word ".repeat(300).strip());
        assertTrue(parts.size() > 5);
        for (String p : parts) assertTrue(p.length() <= 200);
    }

    @Test
    void keepsPageMetadataAndDoesNotMixPages() {
        ParsedDocument doc = new ParsedDocument(List.of(
                new ParsedDocument.PageText(1, null, "Alpha policy text on the first page of the handbook."),
                new ParsedDocument.PageText(2, null, "Beta procedure text on the second page of the handbook.")));
        List<Chunker.TextChunk> chunks = chunker.chunk(UUID.randomUUID(), doc);
        assertEquals(2, chunks.size());
        assertEquals(Integer.valueOf(1), chunks.get(0).page());
        assertTrue(chunks.get(0).text().contains("Alpha"));
        assertEquals(Integer.valueOf(2), chunks.get(1).page());
        assertTrue(chunks.get(1).text().contains("Beta"));
    }

    @Test
    void idsAreStableAndDuplicatePassagesAreDropped() {
        UUID docId = UUID.randomUUID();
        String same = "This exact passage appears on two different pages of the document.";
        ParsedDocument doc = new ParsedDocument(List.of(
                new ParsedDocument.PageText(1, null, same), new ParsedDocument.PageText(2, null, same),
                new ParsedDocument.PageText(3, null, "A different passage that is unique to page three.")));
        List<Chunker.TextChunk> a = chunker.chunk(docId, doc);
        List<Chunker.TextChunk> b = chunker.chunk(docId, doc);
        assertEquals(2, a.size());
        assertEquals(a.get(0).id(), b.get(0).id());
        assertNotEquals(a.get(0).id(), a.get(1).id());
        assertEquals(0, a.get(0).index());
        assertEquals(1, a.get(1).index());
    }

    @Test
    void rejectsInvalidSettings() {
        assertThrows(IllegalArgumentException.class, () -> new Chunker(50, 10));
        assertThrows(IllegalArgumentException.class, () -> new Chunker(200, 200));
    }
}
