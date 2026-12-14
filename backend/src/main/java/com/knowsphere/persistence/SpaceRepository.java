package com.knowsphere.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SpaceRepository {
    public record SpaceRow(UUID id, String name, String role, int documentCount, Instant createdAt) {}
    public record MemberRow(UUID userId, String displayName, String email, String role) {}

    private final JdbcClient jdbc;

    public SpaceRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public UUID create(String name, UUID ownerId) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO knowledge_space (id, name, owner_id) VALUES (:id, :name, :owner)")
                .param("id", id).param("name", name).param("owner", ownerId).update();
        addMember(id, ownerId, "OWNER");
        return id;
    }

    public List<SpaceRow> listForUser(UUID userId) {
        RowMapper<SpaceRow> m = (rs, i) -> new SpaceRow(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("role"), rs.getInt("doc_count"),
                rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant());
        return jdbc.sql("""
                SELECT s.id, s.name, sm.role, s.created_at,
                       (SELECT count(*) FROM document d WHERE d.space_id = s.id) AS doc_count
                FROM knowledge_space s JOIN space_member sm ON sm.space_id = s.id
                WHERE sm.user_id = :user ORDER BY s.created_at""")
                .param("user", userId).query(m).list();
    }

    public int countOwnedBy(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM knowledge_space WHERE owner_id = :u").param("u", userId)
                .query(Integer.class).single();
    }

    public Optional<String> findRole(UUID spaceId, UUID userId) {
        return jdbc.sql("SELECT role FROM space_member WHERE space_id = :s AND user_id = :u")
                .param("s", spaceId).param("u", userId).query(String.class).optional();
    }

    public void addMember(UUID spaceId, UUID userId, String role) {
        jdbc.sql("INSERT INTO space_member (space_id, user_id, role) VALUES (:s, :u, :r) ON CONFLICT DO NOTHING")
                .param("s", spaceId).param("u", userId).param("r", role).update();
    }

    public int removeMember(UUID spaceId, UUID userId) {
        return jdbc.sql("DELETE FROM space_member WHERE space_id = :s AND user_id = :u AND role <> 'OWNER'")
                .param("s", spaceId).param("u", userId).update();
    }

    public List<MemberRow> listMembers(UUID spaceId) {
        return jdbc.sql("""
                SELECT u.id, u.display_name, u.email, sm.role FROM space_member sm
                JOIN app_user u ON u.id = sm.user_id WHERE sm.space_id = :s ORDER BY sm.role, u.display_name""")
                .param("s", spaceId)
                .query((rs, i) -> new MemberRow(rs.getObject("id", UUID.class), rs.getString("display_name"),
                        rs.getString("email"), rs.getString("role")))
                .list();
    }
}
