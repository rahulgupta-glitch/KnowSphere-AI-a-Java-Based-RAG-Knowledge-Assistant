package com.knowsphere.ingestion;

import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class PdfDocumentParser implements DocumentParser {
    private final AppProperties props;

    public PdfDocumentParser(AppProperties props) { this.props = props; }

    @Override
    public DocType supports() { return DocType.PDF; }

    @Override
    public ParsedDocument parse(Path file) {
        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            if (doc.isEncrypted()) throw new IngestionException("Password-protected PDFs are not supported.");
            int pages = doc.getNumberOfPages();
            if (pages > props.ingestion().maxPdfPages()) {
                throw new IngestionException("The PDF has too many pages (limit " + props.ingestion().maxPdfPages() + ").");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<ParsedDocument.PageText> out = new ArrayList<>();
            for (int p = 1; p <= pages; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = TextAnalysis.normalize(stripper.getText(doc));
                if (!text.isBlank()) out.add(new ParsedDocument.PageText(p, null, text));
            }
            if (out.isEmpty()) {
                throw new IngestionException("No extractable text was found. Scanned PDFs (OCR) are not supported yet.");
            }
            return new ParsedDocument(out);
        } catch (InvalidPasswordException e) {
            throw new IngestionException("Password-protected PDFs are not supported.", e);
        } catch (IOException e) {
            throw new IngestionException("The PDF could not be read. It may be corrupted.", e);
        }
    }
}
