package com.knowsphere.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EvalRunRepository {
    public record EvalRunRow(UUID id, UUID spaceId, int datasetSize, int k, String metricsJson, Instant createdAt) {}

    private final JdbcClient jdbc;

    public EvalRunRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public UUID insert(UUID userId, UUID spaceId, int datasetSize, int k, String metricsJson) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO eval_run (id, created_by, space_id, dataset_size, k, metrics) VALUES (:id, :u, :s, :n, :k, CAST(:m AS jsonb))")
                .param("id", id).param("u", userId).param("s", spaceId).param("n", datasetSize).param("k", k).param("m", metricsJson).update();
        return id;
    }

    public List<EvalRunRow> recent(int limit) {
        return jdbc.sql("SELECT id, space_id, dataset_size, k, metrics::text AS metrics, created_at FROM eval_run ORDER BY created_at DESC LIMIT :l")
                .param("l", limit)
                .query((rs, i) -> new EvalRunRow(rs.getObject("id", UUID.class), rs.getObject("space_id", UUID.class),
                        rs.getInt("dataset_size"), rs.getInt("k"), rs.getString("metrics"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
