package org.example.library;

import org.example.auth.UserResponse;
import org.example.controller.AuthController.LoginResponse;
import org.example.workspace.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ScoreApiTest {
    private static final Path STORAGE = Path.of(System.getProperty("java.io.tmpdir"), "natomanija-score-test-" + UUID.randomUUID());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) { registry.add("natomanija.storage.path", STORAGE::toString); }
    @LocalServerPort private int port;
    @Autowired private UserRepository users;
    @Autowired private SongRepository songs;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;
    @Autowired private LibraryService library;
    @Autowired private ScoreService scores;
    @Autowired private PlatformTransactionManager transactions;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void cleanup() {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                List<User> accounts = testEmails.stream().map(email -> users.findByEmail(email).orElse(null)).filter(Objects::nonNull).toList();
                List<Workspace> owned = accounts.stream().flatMap(user -> memberships.findAllByUser_Id(user.getId()).stream())
                        .filter(member -> member.getRole() == WorkspaceRole.OWNER).map(WorkspaceMembership::getWorkspace).toList();
                for (Workspace space : owned) {
                    Long owner = memberships.findAllByWorkspace_IdOrderById(space.getId()).stream()
                            .filter(member -> member.getRole() == WorkspaceRole.OWNER).findFirst().orElseThrow().getUser().getId();
                    for (Song song : songs.search(space.getId(), "")) library.deleteSong(space.getId(), owner, song.getId());
                    memberships.deleteAll(memberships.findAllByWorkspace_IdOrderById(space.getId()));
                }
                memberships.flush(); workspaces.deleteAll(owned); workspaces.flush(); users.deleteAll(accounts);
            });
        } finally { client.close(); }
    }

    @AfterAll
    static void removeTestDirectory() throws Exception {
        if (Files.exists(STORAGE)) {
            try (var files = Files.list(STORAGE)) { assertEquals(0, files.count(), "Testai turi pašalinti savo PDF"); }
            Files.delete(STORAGE);
        }
    }

    @Test
    void ownerUploadsPdfAndMemberReadsExactBytesWithPrivateHeaders() throws Exception {
        Account owner = account(); Account reader = account();
        send("POST", base(owner) + "/members", owner, Map.of("email", reader.user().email()), 201);
        SongResponse song = song(owner);
        byte[] pdf = pdf("First");
        JsonNode uploaded = upload(owner, song.id(), "natos.pdf", pdf, 200);
        assertTrue(uploaded.get("hasScore").asBoolean());
        assertEquals("natos.pdf", uploaded.get("scoreOriginalName").asText());
        assertFalse(uploaded.has("scoreStorageKey"));
        for (Account member : List.of(owner, reader)) {
            HttpResponse<byte[]> response = raw("GET", score(owner, song.id()), member, null, null);
            assertEquals(200, response.statusCode());
            assertArrayEquals(pdf, response.body());
            assertEquals("application/pdf", response.headers().firstValue("Content-Type").orElseThrow());
            assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
            assertEquals("nosniff", response.headers().firstValue("X-Content-Type-Options").orElseThrow());
            assertTrue(response.headers().firstValue("Content-Disposition").orElseThrow().startsWith("inline;"));
        }
        assertEquals(409, raw("POST", base(owner) + "/songs/" + song.id() + "/transpose-preferred", owner, null, null).statusCode());
    }

    @Test
    void replacementRemovesOldFileOnlyAfterCommitAndStoresNewName() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        upload(owner, song.id(), "old.pdf", pdf("First"), 200);
        String oldKey = storageKey(song.id());
        byte[] replacement = pdf("Second");
        upload(owner, song.id(), "../new.pdf", replacement, 200);
        assertFalse(Files.exists(STORAGE.resolve(oldKey)));
        String newKey = storageKey(song.id());
        assertNotEquals(oldKey, newKey);
        assertTrue(Files.exists(STORAGE.resolve(newKey)));
        assertEquals("new.pdf", library.getSong(owner.space(), owner.user().id(), song.id()).scoreOriginalName());
        assertArrayEquals(replacement, raw("GET", score(owner, song.id()), owner, null, null).body());
    }

    @Test
    void pdfRemovalIsIdempotentAndDoesNotDeleteSong() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        upload(owner, song.id(), "natos.pdf", pdf("First"), 200);
        String key = storageKey(song.id());
        send("DELETE", score(owner, song.id()), owner, null, 204);
        send("DELETE", score(owner, song.id()), owner, null, 204);
        assertFalse(Files.exists(STORAGE.resolve(key)));
        SongResponse current = library.getSong(owner.space(), owner.user().id(), song.id());
        assertFalse(current.hasScore()); assertNull(current.scoreOriginalName());
        assertEquals(song.title(), current.title());
        assertError(raw("GET", score(owner, song.id()), owner, null, null), 404, "SCORE_NOT_FOUND");
    }

    @Test
    void deletingSongAlsoRemovesItsPdf() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        upload(owner, song.id(), "natos.pdf", pdf("First"), 200);
        String key = storageKey(song.id());
        send("DELETE", base(owner) + "/songs/" + song.id(), owner, null, 204);
        assertFalse(Files.exists(STORAGE.resolve(key)));
        assertError(raw("GET", score(owner, song.id()), owner, null, null), 404, "SONG_NOT_FOUND");
    }

    @Test
    void metadataEditingAndTranspositionPreservePdf() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        send("PUT", base(owner) + "/songs/" + song.id() + "/progress", owner, Map.of("status", "LEARNING"), 200);
        byte[] contents = pdf("First");
        JsonNode uploaded = upload(owner, song.id(), "natos.pdf", contents, 200);
        assertEquals("LEARNING", uploaded.get("learningStatus").asText());
        assertFalse(uploaded.get("progressUpdatedAt").isNull());
        String key = storageKey(song.id());
        send("PUT", base(owner) + "/songs/" + song.id(), owner,
                Map.of("title", "Pakeistas", "originalKey", "C", "progression", "C Am F G"), 200);
        send("POST", base(owner) + "/songs/" + song.id() + "/transpose", owner, Map.of("endKey", "D"), 200);
        assertEquals(key, storageKey(song.id()));
        assertArrayEquals(contents, raw("GET", score(owner, song.id()), owner, null, null).body());
    }

    @Test
    void failedOrInvalidReplacementLeavesPreviousPdfUntouched() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        byte[] original = pdf("First");
        upload(owner, song.id(), "original.pdf", original, 200);
        String key = storageKey(song.id());
        for (byte[] invalid : List.of(new byte[0], "not a PDF".getBytes(), "%PDF-1.4\nbroken".getBytes())) {
            upload(owner, song.id(), "fake.pdf", invalid, 400);
            assertEquals(key, storageKey(song.id()));
            assertArrayEquals(original, raw("GET", score(owner, song.id()), owner, null, null).body());
        }
    }

    @Test
    void rollbackDeletesNewUploadButKeepsOriginalPdf() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        byte[] original = pdf("First");
        upload(owner, song.id(), "original.pdf", original, 200);
        String oldKey = storageKey(song.id());
        String[] rolledBackKey = new String[1];
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            scores.replace(owner.space(), owner.user().id(), song.id(), new MockMultipartFile("file", "new.pdf", "application/pdf", pdf("Second")));
            rolledBackKey[0] = songs.findById(song.id()).orElseThrow().getScoreStorageKey();
            assertTrue(Files.exists(STORAGE.resolve(oldKey)));
            assertTrue(Files.exists(STORAGE.resolve(rolledBackKey[0])));
            status.setRollbackOnly();
        });
        assertFalse(Files.exists(STORAGE.resolve(rolledBackKey[0])));
        assertEquals(oldKey, storageKey(song.id()));
        assertArrayEquals(original, raw("GET", score(owner, song.id()), owner, null, null).body());
    }

    @Test
    void rolledBackRemovalKeepsOriginalFileAndMetadata() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        byte[] original = pdf("First");
        upload(owner, song.id(), "original.pdf", original, 200);
        String oldKey = storageKey(song.id());
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            scores.remove(owner.space(), owner.user().id(), song.id());
            assertTrue(Files.exists(STORAGE.resolve(oldKey)));
            status.setRollbackOnly();
        });
        assertEquals(oldKey, storageKey(song.id()));
        assertArrayEquals(original, raw("GET", score(owner, song.id()), owner, null, null).body());
    }

    @Test
    void simultaneousReplacementsLeaveOneReferencedFile() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        upload(owner, song.id(), "original.pdf", pdf("First"), 200);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            List<java.util.concurrent.Future<SongResponse>> futures = new ArrayList<>();
            for (String name : List.of("Second", "Third")) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return scores.replace(owner.space(), owner.user().id(), song.id(),
                            new MockMultipartFile("file", name + ".pdf", "application/pdf", pdf(name)));
                }));
            }
            start.countDown();
            for (var future : futures) assertTrue(future.get(20, java.util.concurrent.TimeUnit.SECONDS).hasScore());
        }
        try (var files = Files.list(STORAGE)) { assertEquals(1, files.count()); }
        assertTrue(Files.exists(STORAGE.resolve(storageKey(song.id()))));
        assertEquals(200, raw("GET", score(owner, song.id()), owner, null, null).statusCode());
    }

    @Test
    void pdfEndpointsCheckAuthenticationOwnershipScopeAndRevocation() throws Exception {
        Account owner = account(); Account reader = account(); Account stranger = account();
        JsonNode membership = send("POST", base(owner) + "/members", owner, Map.of("email", reader.user().email()), 201);
        SongResponse song = song(owner);
        upload(owner, song.id(), "natos.pdf", pdf("First"), 200);
        String path = score(owner, song.id());
        for (String method : List.of("GET", "DELETE")) assertError(raw(method, path, null, null, null), 401, "UNAUTHORIZED");
        multipart(path, null, "natos.pdf", pdf("First"), 401);
        multipart(path, reader, "natos.pdf", pdf("First"), 403);
        assertError(raw("DELETE", path, reader, null, null), 403, "FORBIDDEN");
        assertError(raw("GET", path + "?userId=" + owner.user().id(), stranger, null, null), 404, "WORKSPACE_NOT_FOUND");
        multipart(path, stranger, "natos.pdf", pdf("First"), 404);
        assertError(raw("GET", score(reader, song.id()), reader, null, null), 404, "SONG_NOT_FOUND");
        multipart(score(reader, song.id()), reader, "natos.pdf", pdf("First"), 404);
        assertError(raw("GET", score(owner, Long.MAX_VALUE), owner, null, null), 404, "SONG_NOT_FOUND");
        send("DELETE", base(owner) + "/members/" + membership.get("membershipId").asLong(), owner, null, 204);
        assertError(raw("GET", path, reader, null, null), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    void sizeLimitAcceptsTenMiBAndRejectsLargerFileWithoutReplacement() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        byte[] exact = new byte[ScoreService.MAX_BYTES];
        Arrays.fill(exact, (byte)' ');
        byte[] original = pdf("Large");
        System.arraycopy(original, 0, exact, 0, original.length);
        byte[] eof = "%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(eof, 0, exact, exact.length - eof.length, eof.length);
        upload(owner, song.id(), "large.pdf", exact, 200);
        String key = storageKey(song.id());
        upload(owner, song.id(), "too-large.pdf", Arrays.copyOf(exact, exact.length + 1), 413);
        assertEquals(key, storageKey(song.id()));
    }

    @Test
    void wrongContentTypeMissingPartAndMissingDiskFileReturnSafeErrors() throws Exception {
        Account owner = account(); SongResponse song = song(owner);
        assertError(raw("PUT", score(owner, song.id()), owner, "{}".getBytes(), "application/json"), 415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(raw("PUT", score(owner, song.id()), owner, "--test--\r\n".getBytes(), "multipart/form-data; boundary=test"), 400, "INVALID_REQUEST");
        upload(owner, song.id(), "natos.pdf", pdf("First"), 200);
        Files.delete(STORAGE.resolve(storageKey(song.id())));
        assertError(raw("GET", score(owner, song.id()), owner, null, null), 404, "SCORE_NOT_FOUND");
    }

    private Account account() throws Exception {
        String email = "score-api-" + UUID.randomUUID() + "@example.com"; testEmails.add(email);
        UserResponse user = json.treeToValue(send("POST", "/api/auth/register", null,
                Map.of("name", "PDF testas", "email", email, "password", "ScoreTest!"), 201), UserResponse.class);
        LoginResponse login = json.treeToValue(send("POST", "/api/auth/login", null,
                Map.of("email", email, "password", "ScoreTest!"), 200), LoginResponse.class);
        Account partial = new Account(user, login.accessToken(), null);
        Long workspaceId = send("GET", "/api/workspaces", partial, null, 200).get(0).get("id").asLong();
        return new Account(user, login.accessToken(), workspaceId);
    }

    private SongResponse song(Account account) throws Exception {
        return json.treeToValue(send("POST", base(account) + "/songs", account, Map.of("title", "PDF kūrinys"), 201), SongResponse.class);
    }
    private String base(Account account) { return "/api/workspaces/" + account.space(); }
    private String score(Account owner, Long songId) { return base(owner) + "/songs/" + songId + "/score"; }
    private String storageKey(Long songId) { return songs.findById(songId).orElseThrow().getScoreStorageKey(); }
    private JsonNode upload(Account owner, Long songId, String name, byte[] bytes, int expected) throws Exception {
        return multipart(score(owner, songId), owner, name, bytes, expected);
    }
    private JsonNode multipart(String path, Account account, String name, byte[] bytes, int expected) throws Exception {
        String boundary = "score-" + UUID.randomUUID();
        byte[] prefix = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name + "\"\r\nContent-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] suffix = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] body = new byte[prefix.length + bytes.length + suffix.length];
        System.arraycopy(prefix, 0, body, 0, prefix.length);
        System.arraycopy(bytes, 0, body, prefix.length, bytes.length);
        System.arraycopy(suffix, 0, body, prefix.length + bytes.length, suffix.length);
        HttpResponse<byte[]> response = raw("PUT", path, account, body, "multipart/form-data; boundary=" + boundary);
        assertEquals(expected, response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
        if (expected == 413) assertError(response, 413, "SCORE_TOO_LARGE");
        return json.readTree(response.body());
    }
    private JsonNode send(String method, String path, Account account, Object body, int expected) throws Exception {
        HttpResponse<byte[]> response = raw(method, path, account, body == null ? null : json.writeValueAsBytes(body), body == null ? null : "application/json");
        assertEquals(expected, response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
        return expected == 204 ? null : json.readTree(response.body());
    }
    private HttpResponse<byte[]> raw(String method, String path, Account account, byte[] body, String contentType) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(25));
        if (account != null) request.header("Authorization", "Bearer " + account.token());
        if (contentType != null) request.header("Content-Type", contentType);
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }
    private void assertError(HttpResponse<byte[]> response, int status, String code) {
        assertEquals(status, response.statusCode());
        JsonNode error = json.readTree(response.body());
        assertTrue(error.has("code"), new String(response.body(), StandardCharsets.UTF_8));
        assertEquals(code, error.get("code").asText());
        assertEquals(2, error.size());
    }
    private static byte[] pdf(String text) {
        String stream = "BT /F1 20 Tf 50 750 Td (" + text + ") Tj ET\n";
        List<String> objects = List.of("<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
                "<< /Length " + stream.length() + " >>\nstream\n" + stream + "endstream", "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (String object : objects) { offsets.add(pdf.length()); pdf.append(offsets.size()).append(" 0 obj\n").append(object).append("\nendobj\n"); }
        int xref = pdf.length();
        pdf.append("xref\n0 6\n0000000000 65535 f \n");
        for (int offset : offsets) pdf.append(String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        return pdf.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n").toString().getBytes(StandardCharsets.US_ASCII);
    }
    private record Account(UserResponse user, String token, Long space) {
        @Override public String toString() { return "Account[" + user.id() + "]"; }
    }
}
