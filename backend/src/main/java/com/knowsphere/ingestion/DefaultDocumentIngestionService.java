package com.knowsphere.ingestion;

import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.ChunkRepository;
import com.knowsphere.persistence.ChunkRepository.NewChunk;
import com.knowsphere.persistence.DocumentRepository;
import com.knowsphere.persistence.DocumentRepository.DocumentRow;
import com.knowsphere.rag.EmbeddingGateway;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class DefaultDocumentIngestionService implements DocumentIngestionService {
    private final Map<DocType, DocumentParser> parsers;
    private final Chunker chunker;
    private final EmbeddingGateway embeddings;
    private final ChunkRepository chunks;
    private final DocumentRepository documents;
    private final AppProperties props;

    public DefaultDocumentIngestionService(List<DocumentParser> parsers, Chunker chunker, EmbeddingGateway embeddings,
                                           ChunkRepository chunks, DocumentRepository documents, AppProperties props) {
        this.parsers = parsers.stream().collect(Collectors.toMap(DocumentParser::supports, Function.identity()));
        this.chunker = chunker;
        this.embeddings = embeddings;
        this.chunks = chunks;
        this.documents = documents;
        this.props = props;
    }

    @Override
    public IngestionResult ingest(UUID documentId, Path filePath) {
        DocumentRow doc = documents.findById(documentId).orElseThrow(() -> new IngestionException("The document no longer exists."));
        DocType type = DocType.fromFileName(filePath.getFileName().toString())
                .orElseThrow(() -> new IngestionException("Unsupported file type."));
        ParsedDocument parsed = parsers.get(type).parse(filePath);

        List<Chunker.TextChunk> textChunks = chunker.chunk(documentId, parsed);
        if (textChunks.isEmpty()) throw new IngestionException("No usable text was found in the document.");
        if (textChunks.size() > props.ingestion().maxChunksPerDocument()) {
            throw new IngestionException("The document is too large to index (limit " + props.ingestion().maxChunksPerDocument() + " passages).");
        }

        List<float[]> vectors = embeddings.embedAll(textChunks.stream().map(Chunker.TextChunk::text).toList());
        List<NewChunk> rows = new ArrayList<>(textChunks.size());
        for (int i = 0; i < textChunks.size(); i++) {
            Chunker.TextChunk c = textChunks.get(i);
            rows.add(new NewChunk(c.id(), c.index(), c.page(), c.section(), c.text(), c.hash(), vectors.get(i)));
        }
        chunks.replaceChunks(documentId, doc.spaceId(), rows);   // atomic delete + insert
        int pages = (int) parsed.pages().stream().filter(p -> p.page() != null).count();
        return new IngestionResult(documentId, pages, rows.size());
    }
}
