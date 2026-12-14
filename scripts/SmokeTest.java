import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * End-to-end test of a RUNNING KnowSphere stack as both an administrator and a normal user, using a real PDF.
 *
 *   java scripts/SmokeTest.java [baseUrl] [adminEmail] [adminPassword]
 *
 * Defaults: http://localhost:8080, and SMOKE_ADMIN_EMAIL / SMOKE_ADMIN_PASSWORD from the environment.
 * Run from the repository root (it reads evaluation/dataset/sample_policy.pdf). Needs JDK 17+, no other dependencies.
 * It creates a throw-away user and deletes the document it uploaded. Exit code 1 if any check FAILS.
 */
public class SmokeTest {
    static String base;
    static final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    static int pass, fail, warn;

    record Res(int status, String body, HttpResponse<String> raw) {
        Object json() { try { return Json.parse(body); } catch (RuntimeException e) { return null; } }
        Object get(String path) { return Json.path(json(), path); }
    }

    public static void main(String[] args) throws Exception {
        base = (args.length > 0 ? args[0] : "http://localhost:8080").replaceAll("/+$", "");
        String adminEmail = args.length > 1 ? args[1] : System.getenv("SMOKE_ADMIN_EMAIL");
        String adminPass = args.length > 2 ? args[2] : System.getenv("SMOKE_ADMIN_PASSWORD");
        if (adminEmail == null || adminPass == null) {
            System.out.println("Usage: java scripts/SmokeTest.java [baseUrl] <adminEmail> <adminPassword>");
            System.out.println("   (or set SMOKE_ADMIN_EMAIL / SMOKE_ADMIN_PASSWORD)");
            System.exit(2);
        }
        Path pdf = Path.of("evaluation/dataset/sample_policy.pdf");
        if (!Files.exists(pdf)) { System.out.println("Run from the repository root: " + pdf + " not found."); System.exit(2); }
        byte[] pdfBytes = Files.readAllBytes(pdf);
        System.out.println("KnowSphere smoke test against " + base + "\n");

        // ---------- infrastructure ----------
        section("Infrastructure");
        Res health = call("GET", "/api/v1/health", null, null);
        check("health endpoint reports UP", health.status == 200 && "UP".equals(health.get("status")), "status " + health.status);
        Res page = call("GET", "/", null, null);
        check("web UI is served", page.status == 200 && page.body.contains("id=\"root\""), "status " + page.status);
        Res spa = call("GET", "/library", null, null);
        check("UI deep links work (SPA fallback)", spa.status == 200 && spa.body.contains("id=\"root\""), "status " + spa.status);
        check("security headers present", "nosniff".equalsIgnoreCase(page.raw.headers().firstValue("X-Content-Type-Options").orElse("")),
                "X-Content-Type-Options missing");
        check("API rejects anonymous access", call("GET", "/api/v1/spaces", null, null).status == 401, "expected 401");

        // ---------- administrator ----------
        section("Administrator");
        Res bad = call("POST", "/api/v1/auth/login", Json.obj("email", adminEmail, "password", "definitely-wrong-" + UUID.randomUUID()), null);
        check("wrong password is rejected", bad.status == 401, "status " + bad.status);
        Res al = call("POST", "/api/v1/auth/login", Json.obj("email", adminEmail, "password", adminPass), null);
        check("admin can sign in", al.status == 200 && al.get("token") != null, "status " + al.status + " " + al.body);
        if (al.get("token") == null) { summary(); return; }
        String admin = (String) al.get("token");
        check("admin role is ADMIN", "ADMIN".equals(al.get("user.role")), "role " + al.get("user.role"));

        Res diag = call("GET", "/api/v1/admin/diagnostics", null, admin);
        boolean aiOk = true;
        if (diag.status != 200) { check("system check endpoint", false, "status " + diag.status); aiOk = false; }
        else {
            System.out.println("      provider=" + diag.get("provider") + " chat=" + diag.get("chatModel") + " embeddings=" + diag.get("embeddingModel"));
            for (Object c : (List<?>) diag.get("checks")) {
                boolean ok = Boolean.TRUE.equals(Json.path(c, "ok"));
                check("system check: " + Json.path(c, "name"), ok, Json.path(c, "detail") + "  HINT: " + Json.path(c, "hint"));
                if (!ok && String.valueOf(Json.path(c, "name")).contains("model")) aiOk = false;
            }
        }
        if (!aiOk) warn("AI model checks failed: upload/answer tests below will fail until LLM_API_KEY / LLM_MODEL / EMBEDDING_MODEL are fixed.");

        // ---------- normal user ----------
        section("Normal user");
        String userEmail = "smoke-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Res reg = call("POST", "/api/v1/auth/register", Json.obj("email", userEmail, "displayName", "Smoke Tester", "password", "Smoke-Test-" + System.nanoTime()), null);
        check("new user can register", reg.status == 201 && reg.get("token") != null, "status " + reg.status + " " + reg.body);
        if (reg.get("token") == null) { summary(); return; }
        String user = (String) reg.get("token");
        check("new user has role USER", "USER".equals(reg.get("user.role")), "role " + reg.get("user.role"));
        check("user cannot open the admin system check", call("GET", "/api/v1/admin/diagnostics", null, user).status == 403, "expected 403");
        check("user cannot open evaluation", call("GET", "/api/v1/evaluation/runs", null, user).status == 403, "expected 403");
        check("user cannot read the support inbox", call("GET", "/api/v1/support/messages", null, user).status == 403, "expected 403");
        Res spaces = call("GET", "/api/v1/spaces", null, user);
        String spaceId = (String) Json.path(spaces.json(), "0.id");
        check("user gets a private OWNER space", spaceId != null && "OWNER".equals(Json.path(spaces.json(), "0.role")), spaces.body);
        if (spaceId == null) { summary(); return; }

        // ---------- documents ----------
        section("Documents (sample PDF)");
        Res fake = upload(user, spaceId, "fake.pdf", "this is not a pdf".getBytes(StandardCharsets.UTF_8));
        check("fake PDF is rejected by content check", fake.status == 400 && "invalid_file_content".equals(fake.get("code")), "status " + fake.status + " " + fake.body);
        Res up = upload(user, spaceId, "sample_policy.pdf", pdfBytes);
        check("PDF upload accepted", up.status == 202, "status " + up.status + " " + up.body);
        String docId = (String) up.get("id");
        if (docId == null) { summary(); return; }
        Res doc = null;
        for (int i = 0; i < 60; i++) {
            doc = call("GET", "/api/v1/documents/" + docId, null, user);
            String st = String.valueOf(doc.get("status"));
            if (st.equals("COMPLETED") || st.equals("FAILED")) break;
            Thread.sleep(2000);
        }
        boolean indexed = doc != null && "COMPLETED".equals(doc.get("status"));
        check("PDF indexed (status COMPLETED)", indexed, doc == null ? "no response" : "status " + doc.get("status") + " - " + doc.get("errorMessage"));
        if (indexed) {
            check("page count is 4", intEq(doc.get("pageCount"), 4), "pageCount " + doc.get("pageCount"));
            check("passages were created", doc.get("chunkCount") instanceof Number n && n.intValue() > 0, "chunkCount " + doc.get("chunkCount"));
        }
        check("duplicate upload rejected", "duplicate_document".equals(upload(user, spaceId, "copy.pdf", pdfBytes).get("code")), "expected duplicate_document");
        Res list = call("GET", "/api/v1/documents?spaceId=" + spaceId, null, user);
        check("document appears in the library list", list.body.contains(docId), list.body);

        String conversationId = null, firstChunk = null;
        if (indexed) {
            section("Questions and citations (normal user)");
            String[][] qs = {
                {"How many days of employment before I am eligible for remote work?", "90", "1"},
                {"What is the monitor allowance?", "150", "2"},
                {"How quickly must a security incident be reported?", "2 hours", "3"},
                {"How long is customer data retained?", "24 months", "4"}};
            for (String[] q : qs) {
                Res a = ask(user, spaceId, null, q[0]);
                boolean answered = "answered".equals(a.get("status"));
                String answer = String.valueOf(a.get("answer"));
                check("answers: " + q[0], answered && answer.contains(q[1]), a.status + " [" + a.get("status") + "] " + answer);
                List<?> cits = answered ? (List<?>) a.get("citations") : List.of();
                boolean pageOk = cits.stream().anyMatch(c -> String.valueOf(Json.path(c, "page")).replace(".0", "").equals(q[2]) && "sample_policy.pdf".equals(Json.path(c, "documentName")));
                check("   cites sample_policy.pdf page " + q[2], pageOk, "citations " + cits);
                if (conversationId == null && answered) { conversationId = (String) a.get("conversationId"); firstChunk = (String) Json.path(cits.isEmpty() ? null : cits.get(0), "chunkId"); }
            }
            Res follow = ask(user, spaceId, conversationId, "And what is the monthly internet stipend?");
            soft("follow-up question in the same conversation", "answered".equals(follow.get("status")) && String.valueOf(follow.get("answer")).contains("40"), follow.body);
            Res overview = ask(user, spaceId, null, "Summarise this document");
            check("summary request gives a cited overview", "answered".equals(overview.get("status")) && !((List<?>) overview.get("citations")).isEmpty(),
                    overview.status + " " + overview.body);
            Res scoped = call("POST", "/api/v1/chat", Json.obj("spaceId", spaceId, "documentId", docId, "question", "What is the monitor allowance?"), user);
            check("question limited to one document works", "answered".equals(scoped.get("status")) && String.valueOf(scoped.get("answer")).contains("150"), scoped.status + " " + scoped.body);
            Res wrongDoc = call("POST", "/api/v1/chat", Json.obj("spaceId", spaceId, "documentId", UUID.randomUUID().toString(), "question", "What is the monitor allowance?"), user);
            check("unknown document id is rejected (404)", wrongDoc.status == 404, "status " + wrongDoc.status);
            Res none = ask(user, spaceId, null, "What is the cafeteria menu on Friday?");
            check("unanswerable question is declined honestly", "insufficient_evidence".equals(none.get("status")) && ((List<?>) none.get("citations")).isEmpty(), none.body);
            if (firstChunk != null) {
                Res src = call("GET", "/api/v1/chunks/" + firstChunk, null, user);
                check("source viewer returns the cited passage", src.status == 200 && String.valueOf(src.get("content")).length() > 20, "status " + src.status);
            }
            if (conversationId != null) {
                Res conv = call("GET", "/api/v1/conversations/" + conversationId, null, user);
                check("conversation history is saved", conv.status == 200 && ((List<?>) conv.get("messages")).size() >= 4, conv.body);
            }

            section("Isolation and sharing (admin vs normal user)");
            check("admin cannot list the user's documents", call("GET", "/api/v1/documents?spaceId=" + spaceId, null, admin).status == 404, "expected 404");
            check("admin cannot open the user's document", call("GET", "/api/v1/documents/" + docId, null, admin).status == 404, "expected 404");
            check("admin cannot read the user's passages", firstChunk == null || call("GET", "/api/v1/chunks/" + firstChunk, null, admin).status == 404, "expected 404");
            check("admin cannot ask about the user's space", ask(admin, spaceId, null, "What is the monitor allowance?").status == 404, "expected 404");
            check("user shares the space with admin", call("POST", "/api/v1/spaces/" + spaceId + "/members", Json.obj("email", adminEmail), user).status == 202, "expected 202");
            check("admin (member) can now ask", "answered".equals(ask(admin, spaceId, null, "What is the monitor allowance?").get("status")), "member chat failed");
            check("member cannot upload", upload(admin, spaceId, "x.pdf", pdfBytes).status == 403, "expected 403");
            check("member cannot delete", call("DELETE", "/api/v1/documents/" + docId, null, admin).status == 403, "expected 403");

            section("Evaluation (admin)");
            String evalBody = "{\"spaceId\":\"" + spaceId + "\",\"k\":5,\"questions\":["
                + "{\"question\":\"What is the monitor allowance?\",\"expectedDocument\":\"sample_policy.pdf\",\"expectedKeywords\":[\"150 dollars\"],\"answerable\":true},"
                + "{\"question\":\"How long is customer data retained?\",\"expectedDocument\":\"sample_policy.pdf\",\"expectedKeywords\":[\"24 months\"],\"answerable\":true},"
                + "{\"question\":\"What is the cafeteria menu on Friday?\",\"answerable\":false}]}";
            Res ev = call("POST", "/api/v1/evaluation/run", evalBody, admin);
            check("evaluation runs", ev.status == 200, "status " + ev.status + " " + ev.body);
            if (ev.status == 200) {
                soft("evaluation Recall@5 is 100% on this tiny set", numEq(ev.get("metrics.recallAtK"), 1.0), "recallAtK " + ev.get("metrics.recallAtK"));
                soft("evaluation declines the unanswerable question", numEq(ev.get("metrics.noAnswerAccuracy"), 1.0), "noAnswerAccuracy " + ev.get("metrics.noAnswerAccuracy"));
                System.out.println("      p95 latency " + ev.get("metrics.latencyP95Ms") + " ms, errors " + ev.get("metrics.errors"));
            }

            section("Re-index and delete (normal user)");
            Object before = doc.get("chunkCount");
            Res re = call("POST", "/api/v1/documents/" + docId + "/reindex", null, user);
            check("re-index accepted", re.status == 202, "status " + re.status + " " + re.body);
            Res after = null;
            for (int i = 0; i < 60; i++) { Thread.sleep(2000); after = call("GET", "/api/v1/documents/" + docId, null, user);
                if ("COMPLETED".equals(after.get("status")) || "FAILED".equals(after.get("status"))) break; }
            check("re-index keeps the same passage count (no duplicates)", after != null && "COMPLETED".equals(after.get("status")) && String.valueOf(before).equals(String.valueOf(after.get("chunkCount"))),
                    "before " + before + ", after " + (after == null ? null : after.get("chunkCount")));
        }

        section("Support form");
        Res sup = call("POST", "/api/v1/support/contact", Json.obj("name", "Smoke Tester", "email", userEmail, "subject", "Smoke test message", "message", "Automated smoke test message, please ignore."), null);
        check("anonymous support message accepted", sup.status == 202, "status " + sup.status + " " + sup.body);
        check("admin sees it in the support inbox", call("GET", "/api/v1/support/messages", null, admin).body.contains("Smoke test message"), "not found in inbox");

        section("Clean-up");
        if (indexed) {
            check("user deletes the document", call("DELETE", "/api/v1/documents/" + docId, null, user).status == 204, "expected 204");
            check("deleted document is gone", call("GET", "/api/v1/documents/" + docId, null, user).status == 404, "expected 404");
            check("answers no longer use deleted content", "insufficient_evidence".equals(ask(user, spaceId, null, "What is the monitor allowance?").get("status")), "still answered");
        }
        summary();
    }

    // ---------------------------------------------------------------- helpers
    static Res ask(String token, String spaceId, String conversationId, String question) throws Exception {
        String body = conversationId == null ? Json.obj("spaceId", spaceId, "question", question)
                : Json.obj("spaceId", spaceId, "conversationId", conversationId, "question", question);
        return call("POST", "/api/v1/chat", body, token);
    }

    static Res call(String method, String path, String jsonBody, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(120));
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (jsonBody != null) b.header("Content-Type", "application/json");
        HttpRequest.BodyPublisher bp = jsonBody == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(jsonBody);
        HttpResponse<String> r = http.send(b.method(method, bp).build(), HttpResponse.BodyHandlers.ofString());
        return new Res(r.statusCode(), r.body(), r);
    }

    static Res upload(String token, String spaceId, String fileName, byte[] data) throws Exception {
        String boundary = "----ks" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"spaceId\"\r\n\r\n" + spaceId + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/api/v1/documents")).timeout(Duration.ofSeconds(120))
                .header("Authorization", "Bearer " + token).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        return new Res(r.statusCode(), r.body(), r);
    }

    static boolean intEq(Object o, int v) { return o instanceof Number n && n.intValue() == v; }
    static boolean numEq(Object o, double v) { return o instanceof Number n && Math.abs(n.doubleValue() - v) < 1e-9; }
    static void section(String s) { System.out.println("\n== " + s + " =="); }
    static void check(String name, boolean ok, String detail) {
        if (ok) { pass++; System.out.println("  PASS  " + name); }
        else { fail++; System.out.println("  FAIL  " + name + "\n        -> " + trim(detail)); }
    }
    static void soft(String name, boolean ok, String detail) {
        if (ok) { pass++; System.out.println("  PASS  " + name); }
        else { warn++; System.out.println("  WARN  " + name + "\n        -> " + trim(detail)); }
    }
    static void warn(String msg) { warn++; System.out.println("  WARN  " + msg); }
    static String trim(String s) { s = String.valueOf(s).replaceAll("\\s+", " "); return s.length() > 400 ? s.substring(0, 400) + "..." : s; }
    static void summary() {
        System.out.println("\n==============================\n" + pass + " passed, " + fail + " FAILED, " + warn + " warnings");
        System.out.println(fail == 0 ? "RESULT: all hard checks passed." : "RESULT: some checks failed - see FAIL lines above.");
        System.exit(fail == 0 ? 0 : 1);
    }

    /** Tiny JSON reader/writer so the test has no dependencies. */
    static final class Json {
        static String obj(String... kv) {
            StringBuilder sb = new StringBuilder("{");
            for (int i = 0; i < kv.length; i += 2) { if (i > 0) sb.append(','); sb.append(quote(kv[i])).append(':').append(quote(kv[i + 1])); }
            return sb.append('}').toString();
        }
        static String quote(String s) {
            StringBuilder sb = new StringBuilder("\"");
            for (char c : s.toCharArray()) {
                switch (c) { case '"' -> sb.append("\\\""); case '\\' -> sb.append("\\\\"); case '\n' -> sb.append("\\n"); case '\r' -> sb.append("\\r"); case '\t' -> sb.append("\\t");
                    default -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); } }
            }
            return sb.append('"').toString();
        }
        /** Dotted path: "user.role", "checks.0.name". Returns null when absent. */
        static Object path(Object root, String path) {
            Object cur = root;
            for (String part : path.split("\\.")) {
                if (cur instanceof Map<?, ?> m) cur = m.get(part);
                else if (cur instanceof List<?> l) { try { int i = Integer.parseInt(part); cur = i < l.size() ? l.get(i) : null; } catch (NumberFormatException e) { return null; } }
                else return null;
            }
            return cur;
        }
        private final String s; private int i;
        private Json(String s) { this.s = s; }
        static Object parse(String s) { Json j = new Json(s); j.ws(); Object v = j.value(); return v; }
        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private Object value() {
            ws(); char c = s.charAt(i);
            if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (s.charAt(i) == '}') { i++; return m; }
                while (true) { ws(); String k = str(); ws(); i++; m.put(k, value()); ws(); if (s.charAt(i++) == '}') return m; } }
            if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (s.charAt(i) == ']') { i++; return l; }
                while (true) { l.add(value()); ws(); if (s.charAt(i++) == ']') return l; } }
            if (c == '"') return str();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i; while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            return Double.parseDouble(s.substring(st, i));
        }
        private String str() {
            StringBuilder sb = new StringBuilder(); i++;
            while (s.charAt(i) != '"') {
                char c = s.charAt(i++);
                if (c == '\\') { char e = s.charAt(i++);
                    switch (e) { case 'n' -> sb.append('\n'); case 't' -> sb.append('\t'); case 'r' -> sb.append('\r'); case 'b' -> sb.append('\b'); case 'f' -> sb.append('\f');
                        case 'u' -> { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; } default -> sb.append(e); } }
                else sb.append(c);
            }
            i++; return sb.toString();
        }
    }
}
