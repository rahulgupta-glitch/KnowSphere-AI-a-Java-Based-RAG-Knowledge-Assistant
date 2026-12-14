package com.knowsphere.ingestion;

import com.knowsphere.common.TextAnalysis;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TextDocumentParser implements DocumentParser {

    @Override
    public DocType supports() { return DocType.TXT; }

    @Override
    public ParsedDocument parse(Path file) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            text = TextAnalysis.normalize(text);
            if (text.isBlank()) throw new IngestionException("The document contains no text.");
            return new ParsedDocument(List.of(new ParsedDocument.PageText(null, null, text)));
        } catch (CharacterCodingException e) {
            throw new IngestionException("The text file is not valid UTF-8.", e);
        } catch (IOException e) {
            throw new IngestionException("The file could not be read.", e);
        }
    }
}
