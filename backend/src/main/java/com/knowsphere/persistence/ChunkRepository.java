package com.knowsphere.persistence;

import com.knowsphere.rag.RetrievedChunk;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ChunkRepository {
    public record NewChunk(UUID id, int index, Integer page, String section, String content, String hash, float[] embedding) {}
    public record ChunkDetail(UUID chunkId, UUID documentId, String documentName, Integer page, String section, int chunkIndex, String content) {}

    private final JdbcClient jdbc;
    private final JdbcTemplate template;

    public ChunkRepository(JdbcClient jdbc, JdbcTemplate template) {
        this.jdbc = jdbc;
        this.template = template;
    }

    /** pgvector text format, e.g. [0.1,0.2,...]. Rejects NaN/Infinity so a bad embedding can never be stored. */
    public static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 9 + 2).append('[');
        for (int i = 0; i < v.length; i++) {
            if (!Float.isFinite(v[i])) throw new IllegalArgumentException("Non-finite embedding value");
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    /** Idempotent: deletes the document's existing chunks and inserts the new set in a single transaction. */
    @Transactional
    public void replaceChunks(UUID documentId, UUID spaceId, List<NewChunk> chunks) {
        jdbc.sql("DELETE FROM chunk WHERE document_id = :d").param("d", documentId).update();
        if (chunks.isEmpty()) return;
        template.batchUpdate("""
                INSERT INTO chunk (id, document_id, space_id, chunk_index, page, section, content, content_hash, embedding)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS vector))""", new BatchPreparedStatementSetter() {
            @Override public void setValues(PreparedStatement ps, int i) throws SQLException {
                NewChunk c = chunks.get(i);
                ps.setObject(1, c.id());
                ps.setObject(2, documentId);
                ps.setObject(3, spaceId);
                ps.setInt(4, c.index());
                if (c.page() == null) ps.setNull(5, Types.INTEGER); else ps.setInt(5, c.page());
                if (c.section() == null) ps.setNull(6, Types.VARCHAR); else ps.setString(6, c.section());
                ps.setString(7, c.content());
                ps.setString(8, c.hash());
                ps.setString(9, toVectorLiteral(c.embedding()));
            }
            @Override public int getBatchSize() { return chunks.size(); }
        });
    }

    private static final RowMapper<RetrievedChunk> HIT = (rs, i) -> new RetrievedChunk(
            rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class), rs.getString("original_name"),
            (Integer) rs.getObject("page"), rs.getString("section"), rs.getInt("chunk_index"),
            rs.getString("content"), rs.getDouble("similarity"), 0.0);

    /**
     * Nearest-neighbour search. Access control is part of the query: rows are only returned when the
     * user is a member of the chunk's space and the document is fully indexed.
     */
    @Transactional(readOnly = true)
    public List<RetrievedChunk> searchVector(UUID userId, UUID spaceId, UUID documentId, float[] query, int limit) {
        jdbc.sql("SELECT set_config('hnsw.ef_search', '100', true)").query().listOfRows();
        String sql = """
                SELECT c.id, c.document_id, d.original_name, c.page, c.section, c.chunk_index, c.content,
                       1 - (c.embedding <=> CAST(:q AS vector)) AS similarity
                FROM chunk c
                JOIN document d ON d.id = c.document_id AND d.status = 'COMPLETED'
                JOIN space_member sm ON sm.space_id = c.space_id AND sm.user_id = :user
                WHERE c.space_id = :space""" + docFilter(documentId) + """

                ORDER BY c.embedding <=> CAST(:q AS vector)
                LIMIT :limit""";
        var spec = jdbc.sql(sql).param("q", toVectorLiteral(query)).param("user", userId).param("space", spaceId).param("limit", limit);
        if (documentId != null) spec = spec.param("doc", documentId);
        return spec.query(HIT).list();
    }

    /** Optional extra condition so a question can be limited to one document (membership is still enforced separately). */
    private static String docFilter(UUID documentId) {
        return documentId == null ? "" : "\n                  AND c.document_id = :doc";
    }

    /** Full-text (keyword) search with an OR query; similarity is still computed so results can be fused and reranked. */
    @Transactional(readOnly = true)
    public List<RetrievedChunk> searchKeyword(UUID userId, UUID spaceId, UUID documentId, String tsQuery, float[] query, int limit) {
        String sql = """
                SELECT c.id, c.document_id, d.original_name, c.page, c.section, c.chunk_index, c.content,
                       1 - (c.embedding <=> CAST(:q AS vector)) AS similarity
                FROM chunk c
                JOIN document d ON d.id = c.document_id AND d.status = 'COMPLETED'
                JOIN space_member sm ON sm.space_id = c.space_id AND sm.user_id = :user
                WHERE c.space_id = :space""" + docFilter(documentId) + """

                  AND to_tsvector('english', c.content) @@ to_tsquery('english', :tsq)
                ORDER BY ts_rank_cd(to_tsvector('english', c.content), to_tsquery('english', :tsq)) DESC
                LIMIT :limit""";
        var spec = jdbc.sql(sql).param("q", toVectorLiteral(query)).param("user", userId).param("space", spaceId)
                .param("tsq", tsQuery).param("limit", limit);
        if (documentId != null) spec = spec.param("doc", documentId);
        return spec.query(HIT).list();
    }

    /** The first {@code perDocument} passages of each readable document (newest document first), capped at {@code limit}. */
    public List<RetrievedChunk> sampleForOverview(UUID userId, UUID spaceId, UUID documentId, int perDocument, int limit) {
        String sql = """
                SELECT id, document_id, original_name, page, section, chunk_index, content, 1.0 AS similarity FROM (
                    SELECT c.id, c.document_id, d.original_name, c.page, c.section, c.chunk_index, c.content,
                           d.created_at AS doc_created,
                           row_number() OVER (PARTITION BY c.document_id ORDER BY c.chunk_index) AS rn
                    FROM chunk c
                    JOIN document d ON d.id = c.document_id AND d.status = 'COMPLETED'
                    JOIN space_member sm ON sm.space_id = c.space_id AND sm.user_id = :user
                    WHERE c.space_id = :space""" + docFilter(documentId) + """
                ) t
                WHERE rn <= :per
                ORDER BY doc_created DESC, document_id, chunk_index
                LIMIT :limit""";
        var spec = jdbc.sql(sql).param("user", userId).param("space", spaceId).param("per", perDocument).param("limit", limit);
        if (documentId != null) spec = spec.param("doc", documentId);
        return spec.query(HIT).list();
    }

    /** Source viewer: returns the chunk only if the user is a member of its space. */
    public Optional<ChunkDetail> findForUser(UUID chunkId, UUID userId) {
        return jdbc.sql("""
                SELECT c.id, c.document_id, d.original_name, c.page, c.section, c.chunk_index, c.content
                FROM chunk c JOIN document d ON d.id = c.document_id
                JOIN space_member sm ON sm.space_id = c.space_id AND sm.user_id = :user
                WHERE c.id = :id""")
                .param("id", chunkId).param("user", userId)
                .query((rs, i) -> new ChunkDetail(rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class),
                        rs.getString("original_name"), (Integer) rs.getObject("page"), rs.getString("section"),
                        rs.getInt("chunk_index"), rs.getString("content")))
                .optional();
    }
}
