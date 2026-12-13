package org.example.library;

import jakarta.annotation.PreDestroy;
import org.example.controller.LibraryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "natomanija.storage.type", havingValue = "supabase")
public class SupabaseScoreStorage implements ScoreStorage, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(SupabaseScoreStorage.class);
    private final String baseUrl;
    private final String secretKey;
    private final String bucket;
    private final HttpClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    public SupabaseScoreStorage(@Value("${natomanija.supabase.url:}") String url, @Value("${natomanija.supabase.secret-key:}") String secretKey,
                                @Value("${natomanija.supabase.bucket:scores}") String bucket) {
        this.baseUrl = validatedUrl(url);

        if (secretKey == null || !secretKey.matches("sb_secret_[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Nustatykite Supabase serverio SUPABASE_SECRET_KEY (sb_secret_...).");
        }
        if (bucket == null || !bucket.matches("[a-z0-9][a-z0-9_-]{0,62}")) {
            throw new IllegalArgumentException("Nustatykite tinkamą SUPABASE_BUCKET, pvz., scores.");
        }
        this.secretKey = secretKey;
        this.bucket = bucket;
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Override
    public String put(byte[] contents) {
        String key = UUID.randomUUID() + ".pdf";
        HttpRequest request = request("/object/" + bucket + "/" + key)
                .header("Content-Type", "application/pdf").header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(contents)).build();

        HttpResponse<byte[]> response;
        try {
            response = send(request);
        }
        catch (LibraryException error) {
            cleanupFailedUpload(key);
            throw error;
        }
        if (!successful(response)) {
            if (response.statusCode() >= 500) cleanupFailedUpload(key);
            throw unavailable();
        }
        return key;
    }

    @Override
    public byte[] read(String key) {
        validateKey(key);
        HttpResponse<byte[]> response = send(request("/object/authenticated/" + bucket + "/" + key).GET().build());
        if (objectMissing(response)) throw new LibraryException(HttpStatus.NOT_FOUND, "SCORE_NOT_FOUND", "PDF failas nerastas.");
        if (!successful(response)) throw unavailable();
        return response.body();
    }

    @Override
    public void delete(String key) {
        validateKey(key);
        byte[] body = json.writeValueAsBytes(Map.of("prefixes", List.of(key)));
        HttpResponse<byte[]> response = send(request("/object/" + bucket).header("Content-Type", "application/json")
                .method("DELETE", HttpRequest.BodyPublishers.ofByteArray(body)).build());
        if (!successful(response) && !objectMissing(response)) throw unavailable();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + "/storage/v1" + path)).timeout(Duration.ofSeconds(30))
                .header("apikey", secretKey);
    }

    private HttpResponse<byte[]> send(HttpRequest request) {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException error) {
            throw unavailable();
        }
    }

    private boolean successful(HttpResponse<?> response) {
        return response.statusCode() >= 200 && response.statusCode() < 300;
    }

    private boolean objectMissing(HttpResponse<byte[]> response) {
        if (response.statusCode() != 400 && response.statusCode() != 404) return false;
        try {
            var error = json.readTree(response.body());
            String code = error.path("code").asText("");
            if (code.equals("NoSuchBucket") || code.equals("TenantNotFound")) return false;

            return response.statusCode() == 404 || code.equals("NoSuchKey") || error.path("statusCode").asText("").equals("404");
        } catch (RuntimeException error) {
            return response.statusCode() == 404;
        }
    }

    private void cleanupFailedUpload(String key) {
        if (Thread.currentThread().isInterrupted()) return;
        try {
            delete(key);
        } catch (RuntimeException error) {
            log.warn("Nepavyko išvalyti nepavykusio PDF įkėlimo {}.", key);
        }
    }

    private void validateKey(String key) {
        if (key == null || !key.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}\\.pdf")) {
            throw new LibraryException(HttpStatus.NOT_FOUND, "SCORE_NOT_FOUND", "PDF failas nerastas.");
        }
    }

    private String validatedUrl(String value) {
        try {
            URI uri = URI.create(value == null ? "" : value.trim());
            boolean local = "http".equals(uri.getScheme()) && ("127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()));

            if (uri.getHost() == null || (!"https".equals(uri.getScheme()) && !local)
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))) throw new IllegalArgumentException();
            String result = uri.toString();
            return result.endsWith("/") ? result.substring(0, result.length() - 1) : result;
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Nustatykite SUPABASE_URL į projekto HTTPS adresą, pvz., https://project.supabase.co.");
        }
    }

    private LibraryException unavailable() {
        return new LibraryException(HttpStatus.SERVICE_UNAVAILABLE, "SCORE_STORAGE_UNAVAILABLE",
                "PDF saugykla šiuo metu nepasiekiama. Bandykite dar kartą.");
    }

    @Override
    @PreDestroy
    public void close() {
        client.close();
    }
}
