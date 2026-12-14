package com.knowsphere.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ConversationRepository {
    public record ConversationRow(UUID id, UUID userId, UUID spaceId, String title, Instant createdAt, Instant updatedAt) {}
    public record MessageRow(UUID id, UUID conversationId, String role, String content, String status,
                             String citationsJson, Instant createdAt) {}

    private static final RowMapper<ConversationRow> CONV = (rs, i) -> new ConversationRow(
            rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getObject("space_id", UUID.class),
            rs.getString("title"), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant());

    private static final RowMapper<MessageRow> MSG = (rs, i) -> new MessageRow(
            rs.getObject("id", UUID.class), rs.getObject("conversation_id", UUID.class), rs.getString("role"),
            rs.getString("content"), rs.getString("status"), rs.getString("citations"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    public ConversationRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public UUID create(UUID userId, UUID spaceId, String title) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO conversation (id, user_id, space_id, title) VALUES (:id, :u, :s, :t)")
                .param("id", id).param("u", userId).param("s", spaceId).param("t", title).update();
        return id;
    }

    /** A conversation is private to the user who created it. */
    public Optional<ConversationRow> findOwned(UUID id, UUID userId) {
        return jdbc.sql("SELECT id, user_id, space_id, title, created_at, updated_at FROM conversation WHERE id = :id AND user_id = :u")
                .param("id", id).param("u", userId).query(CONV).optional();
    }

    public List<ConversationRow> listForUser(UUID userId, int limit) {
        return jdbc.sql("SELECT id, user_id, space_id, title, created_at, updated_at FROM conversation WHERE user_id = :u ORDER BY updated_at DESC LIMIT :l")
                .param("u", userId).param("l", limit).query(CONV).list();
    }

    public boolean deleteOwned(UUID id, UUID userId) {
        return jdbc.sql("DELETE FROM conversation WHERE id = :id AND user_id = :u").param("id", id).param("u", userId).update() == 1;
    }

    public void touch(UUID id) {
        jdbc.sql("UPDATE conversation SET updated_at = now() WHERE id = :id").param("id", id).update();
    }

    public UUID insertMessage(UUID conversationId, String role, String content, String status, String citationsJson,
                              Integer promptTokens, Integer completionTokens, Integer latencyMs) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO message (id, conversation_id, role, content, status, citations, prompt_tokens, completion_tokens, latency_ms)
                VALUES (:id, :c, :r, :content, :st, CAST(:cit AS jsonb), :pt, :ct, :lat)""")
                .param("id", id).param("c", conversationId).param("r", role).param("content", content)
                .param("st", status).param("cit", citationsJson == null ? "[]" : citationsJson)
                .param("pt", promptTokens, java.sql.Types.INTEGER).param("ct", completionTokens, java.sql.Types.INTEGER)
                .param("lat", latencyMs, java.sql.Types.INTEGER).update();
        return id;
    }

    public List<MessageRow> listMessages(UUID conversationId) {
        return jdbc.sql("SELECT id, conversation_id, role, content, status, citations::text AS citations, created_at FROM message WHERE conversation_id = :c ORDER BY created_at, id")
                .param("c", conversationId).query(MSG).list();
    }

    /** The most recent n messages, oldest first. */
    public List<MessageRow> recentMessages(UUID conversationId, int n) {
        List<MessageRow> rows = new ArrayList<>(jdbc.sql("SELECT id, conversation_id, role, content, status, citations::text AS citations, created_at FROM message WHERE conversation_id = :c ORDER BY created_at DESC, id DESC LIMIT :n")
                .param("c", conversationId).param("n", n).query(MSG).list());
        Collections.reverse(rows);
        return rows;
    }
}
