package com.knowsphere.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CitationParserTest {

    @Test
    void keepsValidMarkersAndStripsUnknownOnes() {
        var p = CitationParser.parse("Remote work is allowed [S1]. Also [S3] and [S9].", 3);
        assertEquals(Set.of(1, 3), p.used());
        assertFalse(p.text().contains("S9"));
        assertTrue(p.text().contains("[S1]"));
    }

    @Test
    void normalisesGroupedMarkers() {
        var p = CitationParser.parse("Both agree [S1, S2].", 2);
        assertEquals(Set.of(1, 2), p.used());
        assertTrue(p.text().contains("[S1][S2]"));
    }

    @Test
    void noMarkersMeansNothingUsed() {
        assertTrue(CitationParser.parse("An answer with no citations at all.", 4).used().isEmpty());
        assertTrue(CitationParser.parse("Only a fake marker [S7].", 2).used().isEmpty());
    }
}
