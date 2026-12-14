package com.knowsphere.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SupportRepository {
    public record SupportRow(UUID id, String name, String email, String subject, String body, String status, Instant createdAt) {}

    private final JdbcClient jdbc;

    public SupportRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public UUID insert(UUID userId, String name, String email, String subject, String body) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO support_message (id, user_id, name, email, subject, body) VALUES (:id, :u, :n, :e, :s, :b)")
                .param("id", id).param("u", userId, java.sql.Types.OTHER).param("n", name).param("e", email)
                .param("s", subject).param("b", body).update();
        return id;
    }

    public void updateStatus(UUID id, String status) {
        jdbc.sql("UPDATE support_message SET status = :s WHERE id = :id").param("s", status).param("id", id).update();
    }

    public List<SupportRow> recent(int limit) {
        return jdbc.sql("SELECT id, name, email, subject, body, status, created_at FROM support_message ORDER BY created_at DESC LIMIT :l")
                .param("l", limit)
                .query((rs, i) -> new SupportRow(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("email"),
                        rs.getString("subject"), rs.getString("body"), rs.getString("status"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
