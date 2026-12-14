package com.knowsphere.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRepository {
    public record DocumentRow(UUID id, UUID spaceId, UUID uploadedBy, String originalName, String contentType,
                              long sizeBytes, String contentHash, String storageKey, String status,
                              String errorMessage, Integer pageCount, int chunkCount, String embeddingModel,
                              Instant createdAt, Instant updatedAt) {}

    /** A document plus the caller's role in its space (null-safe: only returned when the caller is a member). */
    public record AccessibleDocument(DocumentRow doc, String role) {}

    private static final String COLS = """
            d.id, d.space_id, d.uploaded_by, d.original_name, d.content_type, d.size_bytes, d.content_hash,
            d.storage_key, d.status, d.error_message, d.page_count, d.chunk_count, d.embedding_model,
            d.created_at, d.updated_at""";

    private static final RowMapper<DocumentRow> MAPPER = (rs, i) -> new DocumentRow(
            rs.getObject("id", UUID.class), rs.getObject("space_id", UUID.class), rs.getObject("uploaded_by", UUID.class),
            rs.getString("original_name"), rs.getString("content_type"), rs.getLong("size_bytes"),
            rs.getString("content_hash"), rs.getString("storage_key"), rs.getString("status"),
            rs.getString("error_message"), (Integer) rs.getObject("page_count"), rs.getInt("chunk_count"),
            rs.getString("embedding_model"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    public DocumentRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Throws DuplicateKeyException when the same content already exists in the space. */
    public UUID insert(UUID spaceId, UUID uploadedBy, String name, String contentType, long size, String hash, String storageKey) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO document (id, space_id, uploaded_by, original_name, content_type, size_bytes, content_hash, storage_key, status)
                VALUES (:id, :space, :by, :name, :ct, :size, :hash, :key, 'PENDING')""")
                .param("id", id).param("space", spaceId).param("by", uploadedBy).param("name", name)
                .param("ct", contentType).param("size", size).param("hash", hash).param("key", storageKey).update();
        return id;
    }

    public Optional<DocumentRow> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM document d WHERE d.id = :id").param("id", id).query(MAPPER).optional();
    }

    /** Only returns the document if the user is a member of its space. */
    public Optional<AccessibleDocument> findAccessible(UUID id, UUID userId) {
        return jdbc.sql("SELECT " + COLS + ", sm.role AS member_role FROM document d "
                        + "JOIN space_member sm ON sm.space_id = d.space_id AND sm.user_id = :u WHERE d.id = :id")
                .param("id", id).param("u", userId)
                .query((rs, i) -> new AccessibleDocument(MAPPER.mapRow(rs, i), rs.getString("member_role")))
                .optional();
    }

    public List<DocumentRow> listBySpace(UUID spaceId) {
        return jdbc.sql("SELECT " + COLS + " FROM document d WHERE d.space_id = :s ORDER BY d.created_at DESC")
                .param("s", spaceId).query(MAPPER).list();
    }

    /** Atomic claim: exactly one worker can move a document from PENDING to PROCESSING (idempotent ingestion). */
    public boolean claimForProcessing(UUID id) {
        return jdbc.sql("UPDATE document SET status = 'PROCESSING', error_message = NULL, updated_at = now() WHERE id = :id AND status = 'PENDING'")
                .param("id", id).update() == 1;
    }

    /** Re-index is only allowed from a terminal state. */
    public boolean requeue(UUID id) {
        return jdbc.sql("UPDATE document SET status = 'PENDING', error_message = NULL, updated_at = now() WHERE id = :id AND status IN ('COMPLETED','FAILED')")
                .param("id", id).update() == 1;
    }

    public void markCompleted(UUID id, int pages, int chunks, String model) {
        jdbc.sql("UPDATE document SET status = 'COMPLETED', error_message = NULL, page_count = :p, chunk_count = :c, embedding_model = :m, updated_at = now() WHERE id = :id")
                .param("p", pages).param("c", chunks).param("m", model).param("id", id).update();
    }

    public void markFailed(UUID id, String safeMessage) {
        jdbc.sql("UPDATE document SET status = 'FAILED', error_message = :m, updated_at = now() WHERE id = :id")
                .param("m", safeMessage).param("id", id).update();
    }

    public void delete(UUID id) {
        jdbc.sql("DELETE FROM document WHERE id = :id").param("id", id).update();
    }

    /** Documents waiting longer than the given number of seconds (e.g. executor queue was full). */
    public List<UUID> findStalePending(int olderThanSeconds) {
        return jdbc.sql("SELECT id FROM document WHERE status = 'PENDING' AND updated_at < now() - make_interval(secs => :s)")
                .param("s", olderThanSeconds).query((rs, i) -> rs.getObject("id", UUID.class)).list();
    }

    public int failStaleProcessing(int olderThanSeconds) {
        return jdbc.sql("UPDATE document SET status = 'FAILED', error_message = 'Processing timed out. Please re-index the document.', updated_at = now() "
                        + "WHERE status = 'PROCESSING' AND updated_at < now() - make_interval(secs => :s)")
                .param("s", olderThanSeconds).update();
    }

    /** Called at start-up: anything left PROCESSING by a previous run goes back to PENDING. */
    public int resetProcessingToPending() {
        return jdbc.sql("UPDATE document SET status = 'PENDING', updated_at = now() WHERE status = 'PROCESSING'").update();
    }

    public List<UUID> findAllPending() {
        return jdbc.sql("SELECT id FROM document WHERE status = 'PENDING'")
                .query((rs, i) -> rs.getObject("id", UUID.class)).list();
    }
}
