package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.common.ApiException;
import com.knowsphere.document.DocumentService;
import com.knowsphere.persistence.ChunkRepository;
import com.knowsphere.persistence.DocumentRepository.DocumentRow;
import com.knowsphere.security.AuthContext;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {
    private final DocumentService documents;
    private final ChunkRepository chunks;
    private final AuthContext context;

    public DocumentController(DocumentService documents, ChunkRepository chunks, AuthContext context) {
        this.documents = documents;
        this.chunks = chunks;
        this.context = context;
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDto> upload(@RequestParam("spaceId") UUID spaceId, @RequestParam("file") MultipartFile file) {
        DocumentRow d = documents.upload(context.userId(), spaceId, file);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(toDto(d, true));
    }

    @GetMapping("/documents")
    public List<DocumentDto> list(@RequestParam("spaceId") UUID spaceId) {
        UUID user = context.userId();
        // listing requires membership; managing (upload/delete/re-index) requires ownership, which the UI uses to show actions
        boolean owner = "OWNER".equals(documents.roleIn(user, spaceId));
        return documents.list(user, spaceId).stream().map(d -> toDto(d, owner)).toList();
    }

    @GetMapping("/documents/{id}")
    public DocumentDto get(@PathVariable UUID id) {
        var d = documents.get(context.userId(), id);
        return toDto(d.doc(), "OWNER".equals(d.role()));
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        documents.delete(context.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/documents/{id}/reindex")
    public ResponseEntity<DocumentDto> reindex(@PathVariable UUID id) {
        return ResponseEntity.accepted().body(toDto(documents.reindex(context.userId(), id), true));
    }

    /** Source viewer: the passage behind a citation, only for members of the knowledge space. */
    @GetMapping("/chunks/{id}")
    public SourceDto source(@PathVariable UUID id) {
        var c = chunks.findForUser(id, context.userId()).orElseThrow(ApiException::notFound);
        return new SourceDto(c.chunkId(), c.documentId(), c.documentName(), c.page(), c.section(), c.content());
    }

    private static DocumentDto toDto(DocumentRow d, boolean canManage) {
        return new DocumentDto(d.id(), d.spaceId(), d.originalName(), d.status(), d.errorMessage(), d.sizeBytes(),
                d.pageCount(), d.chunkCount(), d.createdAt(), canManage);
    }
}
