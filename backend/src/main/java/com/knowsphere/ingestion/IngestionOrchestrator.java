package com.knowsphere.ingestion;

import com.knowsphere.common.ErrorHints;
import com.knowsphere.common.ExternalServiceException;
import com.knowsphere.persistence.DocumentRepository;
import com.knowsphere.persistence.DocumentRepository.DocumentRow;
import com.knowsphere.rag.EmbeddingGateway;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Runs one document through the pipeline and records the outcome with a safe, user-facing message. */
@Service
public class IngestionOrchestrator {
    private static final Logger log = LoggerFactory.getLogger(IngestionOrchestrator.class);
    private static final String GENERIC_FAILURE = "Processing failed. Please try again later or contact support.";

    private final DocumentRepository documents;
    private final DocumentIngestionService ingestion;
    private final FileStorage storage;
    private final EmbeddingGateway embeddings;

    public IngestionOrchestrator(DocumentRepository documents, DocumentIngestionService ingestion, FileStorage storage,
                                 EmbeddingGateway embeddings) {
        this.documents = documents;
        this.ingestion = ingestion;
        this.storage = storage;
        this.embeddings = embeddings;
    }

    public void process(UUID documentId) {
        if (!documents.claimForProcessing(documentId)) return;     // someone else has it, or it is no longer pending
        DocumentRow doc = documents.findById(documentId).orElse(null);
        if (doc == null) return;
        long start = System.currentTimeMillis();
        try {
            IngestionResult r = ingestion.ingest(documentId, storage.resolve(doc.storageKey()));
            documents.markCompleted(documentId, r.pages(), r.chunks(), embeddings.modelName());
            log.info("Document {} indexed: {} chunks in {} ms", documentId, r.chunks(), System.currentTimeMillis() - start);
        } catch (IngestionException e) {
            log.warn("Document {} rejected: {}", documentId, e.getMessage());
            documents.markFailed(documentId, e.getMessage());
        } catch (ExternalServiceException e) {
            log.error("Document {} failed: AI provider error: {}", documentId, ErrorHints.summarize(e));
            documents.markFailed(documentId, "The AI embedding service rejected the request or could not be reached. "
                    + "Ask the administrator to open Admin > System check.");
        } catch (Exception e) {
            log.error("Document {} failed", documentId, e);
            documents.markFailed(documentId, GENERIC_FAILURE);
        }
    }
}
