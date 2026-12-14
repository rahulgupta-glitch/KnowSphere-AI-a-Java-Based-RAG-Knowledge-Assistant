package com.knowsphere;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

class RagFlowIT extends IntegrationTestBase {
    @Autowired
    JdbcTemplate jdbc;

    private int chunkCount(UUID docId) {
        return jdbc.queryForObject("SELECT count(*) FROM chunk WHERE document_id = ?", Integer.class, docId);
    }

    @Test
    void uploadIndexAskCiteAndRefuse() throws Exception {
        Session a = register();
        UUID doc = uploadAndIndex(a, "handbook.txt", HANDBOOK);
        assertTrue(chunkCount(doc) > 0);

        MvcResult answered = chat(a, null, "How many days of annual leave do employees get?");
        String body = answered.getResponse().getContentAsString();
        assertEquals(200, answered.getResponse().getStatus(), body);
        assertEquals("answered", JsonPath.read(body, "$.status"));
        assertEquals("handbook.txt", JsonPath.read(body, "$.citations[0].documentName"));
        assertTrue(((String) JsonPath.read(body, "$.answer")).contains("25 days"));
        UUID conversationId = UUID.fromString(JsonPath.read(body, "$.conversationId"));

        // follow-up in the same conversation
        MvcResult follow = chat(a, conversationId, "And how long can unused leave be carried over?");
        assertEquals("answered", JsonPath.read(follow.getResponse().getContentAsString(), "$.status"),
                follow.getResponse().getContentAsString());

        mvc.perform(get("/api/v1/conversations/" + conversationId).header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messages.length()").value(4));

        // the source viewer returns the cited passage
        String chunkId = JsonPath.read(body, "$.citations[0].chunkId");
        mvc.perform(get("/api/v1/chunks/" + chunkId).header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").exists());

        // not covered by the documents -> honest refusal, no citations
        MvcResult none = chat(a, null, "What is the capital of Mars?");
        String nb = none.getResponse().getContentAsString();
        assertEquals("insufficient_evidence", JsonPath.read(nb, "$.status"), nb);
        assertEquals(0, ((java.util.List<?>) JsonPath.read(nb, "$.citations")).size());
    }

    @Test
    void duplicateUploadIsRejected() throws Exception {
        Session a = register();
        uploadAndIndex(a, "handbook.txt", HANDBOOK);
        MvcResult again = upload(a, "renamed-copy.txt", HANDBOOK);
        assertEquals(409, again.getResponse().getStatus());
        assertEquals("duplicate_document", JsonPath.read(again.getResponse().getContentAsString(), "$.code"));
    }

    @Test
    void contentThatDoesNotMatchItsExtensionIsRejected() throws Exception {
        Session a = register();
        MvcResult r = upload(a, "fake.pdf", "this is not a pdf");
        assertEquals(400, r.getResponse().getStatus());
        assertEquals("invalid_file_content", JsonPath.read(r.getResponse().getContentAsString(), "$.code"));
    }

    @Test
    void otherUsersCannotSeeOrQueryMyData() throws Exception {
        Session a = register();
        Session b = register();
        UUID doc = uploadAndIndex(a, "handbook.txt", HANDBOOK);
        String chunkId = JsonPath.read(
                chat(a, null, "How many days of annual leave do employees get?").getResponse().getContentAsString(),
                "$.citations[0].chunkId");

        mvc.perform(get("/api/v1/documents/" + doc).header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents").param("spaceId", a.spaceId().toString()).header("Authorization",
                "Bearer " + b.token())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/chunks/" + chunkId).header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/documents/" + doc).header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isNotFound());
        MvcResult stolen = mvc.perform(post("/api/v1/chat").contentType(MediaType.APPLICATION_JSON)
                .content(json("spaceId", a.spaceId().toString(), "question",
                        "How many days of annual leave do employees get?"))
                .header("Authorization", "Bearer " + b.token())).andReturn();
        assertEquals(404, stolen.getResponse().getStatus());
        assertFalse(stolen.getResponse().getContentAsString().contains("handbook"));
    }

    @Test
    void sharedMembersCanReadButNotManage() throws Exception {
        Session owner = register();
        Session member = register();
        String memberEmail = JsonPath
                .read(mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + member.token()))
                        .andReturn().getResponse().getContentAsString(), "$.email");
        UUID doc = uploadAndIndex(owner, "handbook.txt", HANDBOOK);
        mvc.perform(post("/api/v1/spaces/" + owner.spaceId() + "/members").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", memberEmail)).header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isAccepted());

        Session asMember = new Session(member.token(), owner.spaceId());
        MvcResult ok = chat(asMember, null, "How many days of annual leave do employees get?");
        assertEquals("answered", JsonPath.read(ok.getResponse().getContentAsString(), "$.status"));
        assertEquals(403, upload(asMember, "other.txt", HANDBOOK + "\nExtra line for a different hash.").getResponse()
                .getStatus());
        mvc.perform(delete("/api/v1/documents/" + doc).header("Authorization", "Bearer " + member.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void reindexIsIdempotentAndDeleteRemovesEverything() throws Exception {
        Session a = register();
        UUID doc = uploadAndIndex(a, "handbook.txt", HANDBOOK);
        int before = chunkCount(doc);

        mvc.perform(post("/api/v1/documents/" + doc + "/reindex").header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isAccepted());
        awaitStatus(a, doc, "COMPLETED");
        assertEquals(before, chunkCount(doc), "re-indexing must not duplicate chunks");

        mvc.perform(delete("/api/v1/documents/" + doc).header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isNoContent());
        assertEquals(0, chunkCount(doc));
        mvc.perform(get("/api/v1/documents/" + doc).header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isNotFound());
        String after = chat(a, null, "How many days of annual leave do employees get?").getResponse()
                .getContentAsString();
        assertEquals("insufficient_evidence", JsonPath.read(after, "$.status"));
    }

    @Test
    void protectedEndpointsNeedAuthenticationAndAdminsOnlyForEvaluation() throws Exception {
        mvc.perform(get("/api/v1/documents").param("spaceId", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/spaces").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
        Session user = register();
        mvc.perform(get("/api/v1/evaluation/runs").header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void loginDoesNotRevealWhichEmailsExist() throws Exception {
        MvcResult unknown = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", "nobody@example.com", "password", "Whatever-123"))).andReturn();
        MvcResult wrong = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", ADMIN_EMAIL, "password", "Wrong-Password-1"))).andReturn();
        assertEquals(401, unknown.getResponse().getStatus());
        assertEquals(401, wrong.getResponse().getStatus());
        String unknownMessage = JsonPath.read(unknown.getResponse().getContentAsString(), "$.message");
        String wrongMessage = JsonPath.read(wrong.getResponse().getContentAsString(), "$.message");
        assertEquals(unknownMessage, wrongMessage);
    }

    @Test
    void supportMessagesAreStoredEvenWithoutMailConfigured() throws Exception {
        mvc.perform(post("/api/v1/support/contact").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Visitor", "email", "visitor@example.com", "subject", "Question", "message",
                        "Hello, I need some help please.")))
                .andExpect(status().isAccepted());
        Integer n = jdbc.queryForObject("SELECT count(*) FROM support_message WHERE email = 'visitor@example.com'",
                Integer.class);
        assertTrue(n != null && n >= 1);
    }

    @Test
    void adminCanRunEvaluation() throws Exception {
        Session admin = loginAdmin();
        uploadAndIndex(admin, "handbook-eval.txt", HANDBOOK);
        String body = """
                {"spaceId":"%s","k":5,"questions":[
                  {"question":"How many days of annual leave do employees get?","expectedDocument":"handbook-eval.txt","expectedKeywords":["25 days"],"answerable":true},
                  {"question":"What is the capital of Mars?","answerable":false}]}"""
                .formatted(admin.spaceId());
        MvcResult r = mvc.perform(post("/api/v1/evaluation/run").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer " + admin.token())).andReturn();
        String out = r.getResponse().getContentAsString();
        assertEquals(200, r.getResponse().getStatus(), out);
        assertEquals(1.0, ((Number) JsonPath.read(out, "$.metrics.recallAtK")).doubleValue(), 1e-9);
        assertEquals(1.0, ((Number) JsonPath.read(out, "$.metrics.noAnswerAccuracy")).doubleValue(), 1e-9);
        mvc.perform(get("/api/v1/evaluation/runs").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].datasetSize").value(2));
    }
}
