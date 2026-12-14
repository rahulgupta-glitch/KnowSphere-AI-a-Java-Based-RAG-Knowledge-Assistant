package com.knowsphere.ingestion;

import com.knowsphere.common.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/** Validates uploads by extension AND content (magic bytes), so a renamed executable cannot be ingested. */
@Component
public class FileTypeValidator {

    public DocType detect(String fileName, byte[] data) {
        DocType type = DocType.fromFileName(fileName)
                .orElseThrow(() -> ApiException.badRequest("unsupported_file_type", "Only PDF, DOCX and TXT files are supported."));
        if (data.length == 0) throw ApiException.badRequest("empty_file", "The file is empty.");
        boolean ok = switch (type) {
            case PDF -> looksLikePdf(data);
            case DOCX -> looksLikeDocx(data);
            case TXT -> looksLikeText(data);
        };
        if (!ok) throw ApiException.badRequest("invalid_file_content", "The file content does not match its type or is corrupted.");
        return type;
    }

    static boolean looksLikePdf(byte[] d) {
        int limit = Math.min(d.length, 1024);
        byte[] magic = "%PDF-".getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i + magic.length <= limit; i++) {
            boolean match = true;
            for (int j = 0; j < magic.length; j++) if (d[i + j] != magic[j]) { match = false; break; }
            if (match) return true;
        }
        return false;
    }

    static boolean looksLikeDocx(byte[] d) {
        if (d.length < 4 || d[0] != 'P' || d[1] != 'K') return false;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(d))) {
            ZipEntry e;
            int seen = 0;
            while ((e = zis.getNextEntry()) != null && seen++ < 500) {
                if ("word/document.xml".equals(e.getName())) return true;
            }
        } catch (IOException ex) {
            return false;
        }
        return false;
    }

    static boolean looksLikeText(byte[] d) {
        int n = Math.min(d.length, 8192);
        for (int i = 0; i < n; i++) if (d[i] == 0) return false;
        try {
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(d));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }
}
