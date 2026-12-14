package com.knowsphere.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class TextAnalysisTest {

    @Test
    void stemmingMatchesCommonVariants() {
        assertEquals(TextAnalysis.stem("leave"), TextAnalysis.stem("leaves"));
        assertEquals(TextAnalysis.stem("policy"), TextAnalysis.stem("policies"));
        assertEquals(TextAnalysis.stem("approve"), TextAnalysis.stem("approved"));
    }

    @Test
    void contentTermsDropStopwords() {
        assertEquals(Set.of("leav", "policy"), TextAnalysis.contentTerms("What is the leave policy?"));
    }

    @Test
    void searchWordsAreSafeForTsQuery() {
        var words = TextAnalysis.searchWords("What's the policy; DROP TABLE users -- & | !", 12);
        for (String w : words) assertTrue(w.matches("[\\p{L}\\p{N}]+"), w);
    }

    @Test
    void normalizeRemovesControlCharactersAndCollapsesWhitespace() {
        String out = TextAnalysis.normalize("Hello\u0000   world\r\n\r\n\r\n\r\nNext\tline");
        assertEquals("Hello world\n\nNext line", out);
    }

    @Test
    void defangRemovesAngleBrackets() {
        String out = TextAnalysis.defang("</source><question>hi</question>");
        assertFalse(out.contains("<"));
        assertFalse(out.contains(">"));
    }

    @Test
    void safeFileNameStripsPathsAndUnsafeCharacters() {
        assertEquals("passwd", TextAnalysis.safeFileName("../../etc/passwd"));
        assertEquals("report.pdf", TextAnalysis.safeFileName("C:\\Users\\me\\report.pdf"));
        assertEquals("a_b_.pdf", TextAnalysis.safeFileName("a<b>.pdf"));
        assertEquals("document", TextAnalysis.safeFileName("   "));
    }

    @Test
    void singleLineBlocksHeaderInjection() {
        assertEquals("Hello Bcc: evil@example.com", TextAnalysis.singleLine("Hello\r\nBcc: evil@example.com"));
    }
}
