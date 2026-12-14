package com.knowsphere.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {
    public record UserRow(UUID id, String email, String displayName, String passwordHash, String role) {}

    private static final RowMapper<UserRow> MAPPER = (rs, i) -> new UserRow(
            rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("display_name"),
            rs.getString("password_hash"), rs.getString("role"));

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public Optional<UserRow> findByEmail(String email) {
        return jdbc.sql("SELECT id, email, display_name, password_hash, role FROM app_user WHERE lower(email) = lower(:email)")
                .param("email", email).query(MAPPER).optional();
    }

    public Optional<UserRow> findById(UUID id) {
        return jdbc.sql("SELECT id, email, display_name, password_hash, role FROM app_user WHERE id = :id")
                .param("id", id).query(MAPPER).optional();
    }

    /** Throws DuplicateKeyException if the e-mail is already registered (unique index on lower(email)). */
    public UserRow insert(String email, String displayName, String passwordHash, String role) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO app_user (id, email, display_name, password_hash, role) VALUES (:id, :email, :name, :hash, :role)")
                .param("id", id).param("email", email).param("name", displayName)
                .param("hash", passwordHash).param("role", role).update();
        return new UserRow(id, email, displayName, passwordHash, role);
    }
}
