package com.knowsphere.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.knowsphere.common.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class FileTypeValidatorTest {
    private final FileTypeValidator validator = new FileTypeValidator();

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static byte[] zipWith(String entry) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry(entry));
            z.write(bytes("<xml/>"));
            z.closeEntry();
        }
        return out.toByteArray();
    }

    @Test
    void acceptsRealContent() throws IOException {
        assertEquals(DocType.PDF, validator.detect("a.PDF", bytes("%PDF-1.7\n...")));
        assertEquals(DocType.TXT, validator.detect("notes.txt", bytes("héllo wörld")));
        assertEquals(DocType.DOCX, validator.detect("doc.docx", zipWith("word/document.xml")));
    }

    @Test
    void rejectsMismatchedContent() throws IOException {
        assertThrows(ApiException.class, () -> validator.detect("fake.pdf", bytes("just text")));
        assertThrows(ApiException.class, () -> validator.detect("fake.docx", zipWith("other/file.xml")));
        assertThrows(ApiException.class, () -> validator.detect("fake.docx", bytes("plain")));
        assertThrows(ApiException.class, () -> validator.detect("bin.txt", new byte[] {'a', 0, 'b'}));
        assertThrows(ApiException.class, () -> validator.detect("latin1.txt", new byte[] {(byte) 0xE9, (byte) 0xFF, 'a'}));
    }

    @Test
    void rejectsUnsupportedOrEmpty() {
        ApiException e = assertThrows(ApiException.class, () -> validator.detect("virus.exe", bytes("MZ")));
        assertEquals("unsupported_file_type", e.code());
        assertThrows(ApiException.class, () -> validator.detect("noext", bytes("x")));
        assertThrows(ApiException.class, () -> validator.detect("empty.txt", new byte[0]));
    }
}
