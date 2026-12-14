package com.knowsphere.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.knowsphere.TestData;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocumentParserTest {
    @TempDir Path tmp;

    @Test
    void pdfKeepsPageNumbers() throws IOException {
        Path file = tmp.resolve("sample.pdf");
        try (PDDocument doc = new PDDocument()) {
            for (String text : List.of("First page about the leave policy.", "Second page about expense reports.")) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(file.toFile());
        }
        ParsedDocument parsed = new PdfDocumentParser(TestData.props("offline", 0.2)).parse(file);
        assertEquals(2, parsed.pages().size());
        assertEquals(Integer.valueOf(1), parsed.pages().get(0).page());
        assertTrue(parsed.pages().get(0).text().contains("leave policy"));
        assertEquals(Integer.valueOf(2), parsed.pages().get(1).page());
        assertTrue(parsed.pages().get(1).text().contains("expense reports"));
    }

    @Test
    void pdfWithoutTextIsRejectedWithAClearMessage() throws IOException {
        Path file = tmp.resolve("blank.pdf");
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            doc.save(file.toFile());
        }
        IngestionException e = assertThrows(IngestionException.class,
                () -> new PdfDocumentParser(TestData.props("offline", 0.2)).parse(file));
        assertTrue(e.getMessage().contains("OCR"));
    }

    @Test
    void docxKeepsHeadingsAsSections() throws IOException {
        Path file = tmp.resolve("sample.docx");
        try (XWPFDocument doc = new XWPFDocument(); OutputStream out = Files.newOutputStream(file)) {
            XWPFParagraph h = doc.createParagraph();
            h.setStyle("Heading1");
            h.createRun().setText("Annual leave");
            doc.createParagraph().createRun().setText("Employees receive 25 days of paid leave.");
            XWPFParagraph h2 = doc.createParagraph();
            h2.setStyle("Heading1");
            h2.createRun().setText("Expenses");
            doc.createParagraph().createRun().setText("Submit reports within 30 days.");
            doc.write(out);
        }
        ParsedDocument parsed = new DocxDocumentParser().parse(file);
        assertEquals(2, parsed.pages().size());
        assertEquals("Annual leave", parsed.pages().get(0).section());
        assertTrue(parsed.pages().get(0).text().contains("25 days"));
        assertEquals("Expenses", parsed.pages().get(1).section());
    }

    @Test
    void textParserRejectsInvalidUtf8() throws IOException {
        Path ok = tmp.resolve("ok.txt");
        Files.writeString(ok, "\uFEFFHello wörld, this is a plain text document.", StandardCharsets.UTF_8);
        assertTrue(new TextDocumentParser().parse(ok).pages().get(0).text().startsWith("Hello"));
        Path bad = tmp.resolve("bad.txt");
        Files.write(bad, new byte[] {(byte) 0xE9, (byte) 0xFF, 'a'});
        assertThrows(IngestionException.class, () -> new TextDocumentParser().parse(bad));
    }
}
