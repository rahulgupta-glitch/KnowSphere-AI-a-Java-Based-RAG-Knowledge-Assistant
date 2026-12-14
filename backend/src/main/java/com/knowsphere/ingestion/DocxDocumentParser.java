package com.knowsphere.ingestion;

import com.knowsphere.common.TextAnalysis;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

/** DOCX has no reliable page numbers, so the nearest preceding heading is kept as the "section" metadata. */
@Component
public class DocxDocumentParser implements DocumentParser {

    @Override
    public DocType supports() { return DocType.DOCX; }

    @Override
    public ParsedDocument parse(Path file) {
        try (InputStream in = Files.newInputStream(file); XWPFDocument doc = new XWPFDocument(in)) {
            List<ParsedDocument.PageText> out = new ArrayList<>();
            String section = null;
            StringBuilder body = new StringBuilder();
            for (IBodyElement el : doc.getBodyElements()) {
                if (el instanceof XWPFParagraph p) {
                    String text = p.getText() == null ? "" : p.getText().strip();
                    if (text.isEmpty()) { body.append('\n'); continue; }
                    if (isHeading(p)) {
                        flush(out, section, body);
                        section = TextAnalysis.truncate(text, 200);
                    } else {
                        body.append(text).append('\n');
                    }
                } else if (el instanceof XWPFTable t) {
                    for (XWPFTableRow row : t.getRows()) {
                        String line = row.getTableCells().stream().map(XWPFTableCell::getText)
                                .map(String::strip).filter(s -> !s.isEmpty()).collect(Collectors.joining(" | "));
                        if (!line.isEmpty()) body.append(line).append('\n');
                    }
                }
            }
            flush(out, section, body);
            if (out.isEmpty()) throw new IngestionException("The document contains no extractable text.");
            return new ParsedDocument(out);
        } catch (IOException | RuntimeException e) {
            if (e instanceof IngestionException ie) throw ie;
            throw new IngestionException("The DOCX file could not be read. It may be corrupted.", e);
        }
    }

    private static boolean isHeading(XWPFParagraph p) {
        String style = p.getStyle();
        return style != null && (style.startsWith("Heading") || style.equals("Title"));
    }

    private static void flush(List<ParsedDocument.PageText> out, String section, StringBuilder body) {
        String text = TextAnalysis.normalize(body.toString());
        if (!text.isBlank()) out.add(new ParsedDocument.PageText(null, section, text));
        body.setLength(0);
    }
}
