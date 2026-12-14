package com.knowsphere.document;

import com.knowsphere.common.ApiException;
import com.knowsphere.common.Hashing;
import com.knowsphere.common.RateLimiter;
import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import com.knowsphere.ingestion.DocType;
import com.knowsphere.ingestion.DocumentQueuedEvent;
import com.knowsphere.ingestion.FileStorage;
import com.knowsphere.ingestion.FileTypeValidator;
import com.knowsphere.persistence.DocumentRepository;
import com.knowsphere.persistence.DocumentRepository.AccessibleDocument;
import com.knowsphere.persistence.DocumentRepository.DocumentRow;
import com.knowsphere.security.AccessService;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Document lifecycle: upload (validated, de-duplicated), list, inspect, re-index and delete. */
@Service
public class DocumentService {
    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentRepository documents;
    private final AccessService access;
    private final FileTypeValidator validator;
    private final FileStorage storage;
    private final ApplicationEventPublisher events;
    private final RateLimiter limiter;
    private final AppProperties props;

    public DocumentService(DocumentRepository documents, AccessService access, FileTypeValidator validator, FileStorage storage,
                           ApplicationEventPublisher events, RateLimiter limiter, AppProperties props) {
        this.documents = documents;
        this.access = access;
        this.validator = validator;
        this.storage = storage;
        this.events = events;
        this.limiter = limiter;
        this.props = props;
    }

    @Transactional
    public DocumentRow upload(UUID userId, UUID spaceId, MultipartFile file) {
        access.requireOwner(spaceId, userId);
        limiter.check("upload:" + userId, props.rateLimit().uploadPerMinute(), Duration.ofMinutes(1));
        if (file == null || file.isEmpty()) throw ApiException.badRequest("empty_file", "The file is empty.");
        if (file.getSize() > props.storage().maxFileBytes()) {
            throw new ApiException(org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE, "file_too_large", "The file exceeds the maximum upload size.");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("unreadable_file", "The file could not be read.");
        }
        String name = TextAnalysis.safeFileName(file.getOriginalFilename());
        DocType type = validator.detect(name, data);
        String hash = Hashing.sha256Hex(data);

        String key = storage.save(UUID.randomUUID(), type, data);
        try {
            UUID id = documents.insert(spaceId, userId, name, type.contentType(), data.length, hash, key);
            events.publishEvent(new DocumentQueuedEvent(id));      // handled after commit, in the background
            return documents.findById(id).orElseThrow();
        } catch (DuplicateKeyException e) {
            storage.deleteQuietly(key);
            throw ApiException.conflict("duplicate_document", "This file has already been uploaded to this knowledge space.");
        } catch (RuntimeException e) {
            storage.deleteQuietly(key);
            throw e;
        }
    }

    /** The caller's role (OWNER or MEMBER) in the space; 404 if not a member. */
    public String roleIn(UUID userId, UUID spaceId) { return access.requireMember(spaceId, userId); }

    public List<DocumentRow> list(UUID userId, UUID spaceId) {
        access.requireMember(spaceId, userId);
        return documents.listBySpace(spaceId);
    }

    public AccessibleDocument get(UUID userId, UUID documentId) {
        return documents.findAccessible(documentId, userId).orElseThrow(ApiException::notFound);
    }

    public void delete(UUID userId, UUID documentId) {
        AccessibleDocument d = get(userId, documentId);
        if (!"OWNER".equals(d.role())) throw ApiException.forbidden("Only the owner of this knowledge space can delete documents.");
        documents.delete(documentId);                           // chunks + vectors are removed by ON DELETE CASCADE
        storage.deleteQuietly(d.doc().storageKey());
        log.info("Document {} deleted", documentId);
    }

    @Transactional
    public DocumentRow reindex(UUID userId, UUID documentId) {
        AccessibleDocument d = get(userId, documentId);
        if (!"OWNER".equals(d.role())) throw ApiException.forbidden("Only the owner of this knowledge space can re-index documents.");
        if (!documents.requeue(documentId)) {
            throw ApiException.conflict("already_processing", "The document is already being processed.");
        }
        events.publishEvent(new DocumentQueuedEvent(documentId));
        return documents.findById(documentId).orElseThrow();
    }
}
