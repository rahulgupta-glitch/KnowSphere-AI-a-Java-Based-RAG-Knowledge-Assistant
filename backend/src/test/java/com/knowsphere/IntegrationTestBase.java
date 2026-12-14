package com.knowsphere;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Real PostgreSQL + pgvector (Testcontainers), the full Spring context, the offline AI provider. Requires Docker. */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestBase {
    static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("knowsphere").withUsername("knowsphere").withPassword("test");

    static final String ADMIN_EMAIL = "admin@example.com";
    static final String ADMIN_PASSWORD = "Admin-Password-123";
    static final String HANDBOOK = """
            Annual leave: Full-time employees receive 25 days of paid annual leave per calendar year. Unused leave can be carried over for three months.

            Remote work: Employees may work remotely up to two days per week with manager approval. Equipment is provided by the company.

            Expenses: Expense reports must be submitted within 30 days. Receipts are required for all purchases above 25 dollars.
            """;

    static {
        DB.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) throws IOException {
        r.add("spring.datasource.url", DB::getJdbcUrl);
        r.add("spring.datasource.username", DB::getUsername);
        r.add("spring.datasource.password", DB::getPassword);
        r.add("knowsphere.ai.provider", () -> "offline");
        r.add("knowsphere.rag.min-relevance", () -> "0.22");
        r.add("knowsphere.security.jwt-secret", () -> "integration-test-secret-integration-test-secret");
        r.add("knowsphere.security.admin-email", () -> ADMIN_EMAIL);
        r.add("knowsphere.security.admin-password", () -> ADMIN_PASSWORD);
        r.add("knowsphere.storage.dir", () -> {
            try { return Files.createTempDirectory("knowsphere-it").toString(); } catch (IOException e) { throw new RuntimeException(e); }
        });
        r.add("knowsphere.rate-limit.chat-per-minute", () -> "1000");
        r.add("knowsphere.rate-limit.upload-per-minute", () -> "1000");
        r.add("knowsphere.rate-limit.login-per-minute", () -> "1000");
    }

    @Autowired protected MockMvc mvc;

    protected record Session(String token, UUID spaceId) {}

    protected static String json(String... kv) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append('"').append(kv[i]).append("\":\"").append(kv[i + 1].replace("\"", "\\\"")).append('"');
        }
        return sb.append('}').toString();
    }

    protected Session register() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        MvcResult r = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", email, "displayName", "Test User", "password", "Correct-Horse-9")))
                .andExpect(status().isCreated()).andReturn();
        return sessionFor(JsonPath.read(r.getResponse().getContentAsString(), "$.token"));
    }

    protected Session loginAdmin() throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))).andExpect(status().isOk()).andReturn();
        return sessionFor(JsonPath.read(r.getResponse().getContentAsString(), "$.token"));
    }

    private Session sessionFor(String token) throws Exception {
        MvcResult spaces = mvc.perform(get("/api/v1/spaces").header("Authorization", "Bearer " + token)).andExpect(status().isOk()).andReturn();
        String id = JsonPath.read(spaces.getResponse().getContentAsString(), "$[0].id");
        return new Session(token, UUID.fromString(id));
    }

    protected MvcResult upload(Session s, String name, String content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
        return mvc.perform(multipart("/api/v1/documents").file(file).param("spaceId", s.spaceId().toString())
                .header("Authorization", "Bearer " + s.token())).andReturn();
    }

    protected UUID uploadAndIndex(Session s, String name, String content) throws Exception {
        MvcResult r = upload(s, name, content);
        org.junit.jupiter.api.Assertions.assertEquals(202, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        UUID id = UUID.fromString(JsonPath.read(r.getResponse().getContentAsString(), "$.id"));
        awaitStatus(s, id, "COMPLETED");
        return id;
    }

    protected void awaitStatus(Session s, UUID docId, String expected) {
        Awaitility.await().atMost(30, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS).untilAsserted(() -> {
            MvcResult r = mvc.perform(get("/api/v1/documents/" + docId).header("Authorization", "Bearer " + s.token())).andReturn();
            org.junit.jupiter.api.Assertions.assertEquals(expected, JsonPath.read(r.getResponse().getContentAsString(), "$.status"));
        });
    }

    protected MvcResult chat(Session s, UUID conversationId, String question) throws Exception {
        String body = conversationId == null
                ? json("spaceId", s.spaceId().toString(), "question", question)
                : json("spaceId", s.spaceId().toString(), "conversationId", conversationId.toString(), "question", question);
        return mvc.perform(post("/api/v1/chat").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer " + s.token())).andReturn();
    }
}
