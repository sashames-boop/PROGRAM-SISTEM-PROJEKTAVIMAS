package org.example.library;

import com.sun.net.httpserver.HttpServer;
import org.example.controller.LibraryException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class SupabaseScoreStorageTest {
    private static final String SECRET = "sb_secret_test_only_not_a_real_key";
    private static final String KEY = "12345678-1234-1234-1234-123456789abc.pdf";
    private HttpServer server;
    private SupabaseScoreStorage storage;
    private String url;
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();
    private volatile Function<Recorded, Reply> responder = request -> reply(200, "{}");

    @BeforeEach
    void startLocalStorageApi() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            Recorded request = new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers.getFirst("apikey"), headers.getFirst("Authorization"), headers.getFirst("Content-Type"),
                    headers.getFirst("x-upsert"), exchange.getRequestBody().readAllBytes());
            requests.add(request);
            Reply response = responder.apply(request);
            if (response.status() == 307) exchange.getResponseHeaders().set("Location", "https://invalid.example/no-secret");
            exchange.sendResponseHeaders(response.status(), response.body().length == 0 ? -1 : response.body().length);
            if (response.body().length != 0) exchange.getResponseBody().write(response.body());
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
        storage = new SupabaseScoreStorage(url + "/", SECRET, "scores");
    }

    @AfterEach
    void close() {
        storage.close();
        server.stop(0);
    }

    @Test
    void uploadDownloadAndDeleteUsePrivateApiWithServerKeyAndOpaqueName() {
        byte[] bytes = "%PDF-1.4\ntest\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        responder = request -> request.method().equals("GET") ? new Reply(200, bytes) : reply(200, "[]");
        String key = storage.put(bytes);
        assertTrue(key.matches("[a-f0-9-]{36}\\.pdf"));
        assertArrayEquals(bytes, storage.read(key));
        storage.delete(key);
        assertEquals(3, requests.size());
        Recorded upload = requests.get(0);
        assertEquals("POST", upload.method());
        assertEquals("/storage/v1/object/scores/" + key, upload.path());
        assertEquals("application/pdf", upload.contentType());
        assertEquals("false", upload.upsert());
        assertArrayEquals(bytes, upload.body());
        assertEquals("/storage/v1/object/authenticated/scores/" + key, requests.get(1).path());
        Recorded deletion = requests.get(2);
        assertEquals("DELETE", deletion.method());
        assertEquals("/storage/v1/object/scores", deletion.path());
        assertEquals(key, JsonMapper.builder().build().readTree(deletion.body()).get("prefixes").get(0).asText());
        for (Recorded request : requests) {
            assertEquals(SECRET, request.apikey());
            assertNull(request.authorization());
            assertFalse(request.path().contains(SECRET));
        }
    }

    @Test
    void missingObjectIncludesNewAndLegacyErrorFormats() {
        for (Reply response : List.of(reply(404, "{\"code\":\"NoSuchKey\"}"),
                reply(400, "{\"statusCode\":\"404\",\"error\":\"not_found\"}"), reply(404, "not-json"))) {
            responder = request -> response;
            LibraryException error = assertThrows(LibraryException.class, () -> storage.read(KEY));
            assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
            assertEquals("SCORE_NOT_FOUND", error.getCode());
        }
    }

    @Test
    void remoteAuthenticationBucketAndServerErrorsNeverExposeResponseOrSecret() {
        for (Reply response : List.of(reply(401, SECRET), reply(403, SECRET), reply(429, SECRET), reply(500, SECRET),
                reply(404, "{\"code\":\"NoSuchBucket\"}"), reply(404, "{\"code\":\"TenantNotFound\"}"))) {
            responder = request -> response;
            LibraryException error = assertThrows(LibraryException.class, () -> storage.read(KEY));
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
            assertEquals("SCORE_STORAGE_UNAVAILABLE", error.getCode());
            assertFalse(error.getMessage().contains(SECRET));
        }
    }

    @Test
    void deletingMissingObjectIsIdempotentButMissingBucketIsNotHidden() {
        for (Reply response : List.of(reply(200, "[]"), reply(204, ""), reply(404, "{\"code\":\"NoSuchKey\"}"))) {
            responder = request -> response;
            assertDoesNotThrow(() -> storage.delete(KEY));
        }
        responder = request -> reply(404, "{\"code\":\"NoSuchBucket\"}");
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(LibraryException.class, () -> storage.delete(KEY)).getStatus());
    }

    @Test
    void configurationRejectsUnsafeUrlsPublicKeysAndPathLikeBucketsWithoutEchoingKeys() {
        for (String invalid : List.of("", "not a URL", "http://external.example", "ftp://project.example",
                "https://user:password@project.example", "https://project.example/?token=hidden", "https://project.example/storage/v1")) {
            assertThrows(IllegalArgumentException.class, () -> new SupabaseScoreStorage(invalid, SECRET, "scores"));
        }
        for (String invalid : List.of("", "sb_publishable_public", "eyJ_legacy_key", SECRET + "\r\nheader: value")) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new SupabaseScoreStorage(url, invalid, "scores"));
            assertFalse(error.getMessage().contains(SECRET));
        }
        for (String invalid : List.of("", "../scores", "scores/files", "scores?public=true", "a".repeat(64))) {
            assertThrows(IllegalArgumentException.class, () -> new SupabaseScoreStorage(url, SECRET, invalid));
        }
        assertTrue(requests.isEmpty());
    }

    @Test
    void invalidObjectNamesNeverReachRemoteServer() {
        for (String invalid : Arrays.asList(null, "", "../private.pdf", "..\\private.pdf", "name.pdf", KEY + "?download=true")) {
            assertThrows(LibraryException.class, () -> storage.read(invalid));
            assertThrows(LibraryException.class, () -> storage.delete(invalid));
        }
        assertTrue(requests.isEmpty());
    }

    @Test
    void unavailableServerReturnsGenericStorageError() {
        server.stop(0);
        LibraryException error = assertThrows(LibraryException.class, () -> storage.read(KEY));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertFalse(error.getMessage().contains(url));
        assertFalse(error.getMessage().contains(SECRET));
    }

    @Test
    void failedUploadAttemptsToRemoveItsOwnPossiblePartialObject() {
        responder = request -> request.method().equals("POST") ? reply(500, SECRET) : reply(200, "[]");
        assertThrows(LibraryException.class, () -> storage.put(new byte[]{1, 2}));
        assertEquals(2, requests.size());
        String uploadKey = requests.get(0).path().substring(requests.get(0).path().lastIndexOf('/') + 1);
        assertEquals(uploadKey, JsonMapper.builder().build().readTree(requests.get(1).body()).get("prefixes").get(0).asText());
    }

    @Test
    void uploadConflictDoesNotDeleteExistingObject() {
        responder = request -> reply(409, "{\"code\":\"ResourceAlreadyExists\"}");
        assertThrows(LibraryException.class, () -> storage.put(new byte[]{1}));
        assertEquals(1, requests.size());
    }

    @Test
    void redirectsAreNotFollowedWithSecretKey() {
        responder = request -> reply(307, "redirect");
        assertThrows(LibraryException.class, () -> storage.read(KEY));
        assertEquals(1, requests.size());
    }

    @Test
    void interruptedRequestPreservesThreadFlag() {
        try {
            Thread.currentThread().interrupt();
            assertThrows(LibraryException.class, () -> storage.read(KEY));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }

    @Test
    void springSelectsExactlyOneStorageAndLocalDoesNotRequireCloudCredentials() {
        var runner = new ApplicationContextRunner().withUserConfiguration(LocalScoreStorage.class, SupabaseScoreStorage.class);
        runner.run(context -> assertInstanceOf(LocalScoreStorage.class, context.getBean(ScoreStorage.class)));
        runner.withPropertyValues("natomanija.storage.type=supabase", "natomanija.supabase.url=" + url,
                "natomanija.supabase.secret-key=" + SECRET, "natomanija.supabase.bucket=scores")
                .run(context -> {
                    assertInstanceOf(SupabaseScoreStorage.class, context.getBean(ScoreStorage.class));
                    assertEquals(1, context.getBeansOfType(ScoreStorage.class).size());
                });
    }

    private static Reply reply(int status, String body) { return new Reply(status, body.getBytes(StandardCharsets.UTF_8)); }
    private record Reply(int status, byte[] body) { }
    private record Recorded(String method, String path, String apikey, String authorization,
                            String contentType, String upsert, byte[] body) { }
}
