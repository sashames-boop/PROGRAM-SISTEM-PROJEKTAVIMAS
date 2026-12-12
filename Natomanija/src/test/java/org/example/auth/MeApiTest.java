package org.example.auth;

import org.example.controller.ApiError;
import org.example.library.UserRepository;
import org.example.workspace.Workspace;
import org.example.workspace.WorkspaceMembership;
import org.example.workspace.WorkspaceMembershipRepository;
import org.example.workspace.WorkspaceRepository;
import org.example.workspace.WorkspaceRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MeApiTest {

    private static final String PASSWORD = "ManoSlaptazodis!";

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Autowired
    private JwtEncoder encoder;

    @Autowired
    private Clock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void removeTestAccounts() {
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                for (String email : testEmails) {
                    userRepository.findByEmail(email).ifPresent(user -> {
                        List<WorkspaceMembership> memberships = membershipRepository.findAllByUser_Id(user.getId());
                        List<Workspace> ownedWorkspaces = memberships.stream()
                                .filter(membership -> membership.getRole() == WorkspaceRole.OWNER)
                                .map(WorkspaceMembership::getWorkspace)
                                .toList();

                        membershipRepository.deleteAll(memberships);
                        membershipRepository.flush();
                        workspaceRepository.deleteAll(ownedWorkspaces);
                        workspaceRepository.flush();
                        userRepository.delete(user);
                    });
                }
            });
        } finally {
            httpClient.close();
        }
    }

    @Test
    void unauthenticatedRequestReturns401JsonWithoutSession() throws Exception {
        HttpResponse<String> response = get("/api/me", null);

        assertUnauthorized(response);
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
        assertTrue(cookies.getCookieStore().getCookies().isEmpty());
    }

    @Test
    void htmlRequestDoesNotRedirectToLogin() throws Exception {
        HttpResponse<String> response = getWithAuthorization("/api/me", null, "text/html");

        assertUnauthorized(response);
        assertTrue(response.headers().firstValue("Location").isEmpty());
    }

    @Test
    void loggedInUserReceivesOwnPublicDataWithoutChangingDatabaseOrCreatingSession() throws Exception {
        Account account = registerAndLogin();
        RowCounts before = rowCounts();

        HttpResponse<String> response = get("/api/me", account.login().accessToken());

        assertEquals(200, response.statusCode());
        assertJsonContentType(response);
        assertEquals(account.user(), jsonMapper.readValue(response.body(), UserResponse.class));
        var json = jsonMapper.readTree(response.body());
        assertEquals(4, json.size());
        assertFalse(json.has("password"));
        assertFalse(json.has("passwordHash"));
        assertFalse(json.has("accessToken"));
        assertFalse(response.body().contains(PASSWORD));
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
        assertTrue(cookies.getCookieStore().getCookies().isEmpty());
        assertEquals(before, rowCounts());
    }

    @Test
    void tokenIdentityOverridesUserIdParameterAndIsNotRememberedBetweenRequests() throws Exception {
        Account first = registerAndLogin();
        Account second = registerAndLogin();

        HttpResponse<String> spoofedId = get("/api/me?userId=" + second.user().id(), first.login().accessToken());
        HttpResponse<String> secondIdentity = get("/api/me", second.login().accessToken());

        assertEquals(200, spoofedId.statusCode());
        assertEquals(first.user(), jsonMapper.readValue(spoofedId.body(), UserResponse.class));
        assertEquals(200, secondIdentity.statusCode());
        assertEquals(second.user(), jsonMapper.readValue(secondIdentity.body(), UserResponse.class));
        assertUnauthorized(get("/api/me", null));
        assertTrue(cookies.getCookieStore().getCookies().isEmpty());
    }

    @Test
    void unsupportedSchemeOrMalformedBearerTokenReturns401() throws Exception {
        for (String authorization : List.of("Bearer ne-zetonas", "Bearer a.b.c", "Basic dGVzdDp0ZXN0")) {
            assertUnauthorized(getWithAuthorization("/api/me", authorization, "application/json"));
        }
    }

    @Test
    void changedPayloadAndWrongSigningKeyReturn401() throws Exception {
        Account first = registerAndLogin();
        Account second = registerAndLogin();
        String[] original = first.login().accessToken().split("\\.");
        String[] another = second.login().accessToken().split("\\.");
        String tampered = original[0] + "." + another[1] + "." + original[2];
        assertUnauthorized(get("/api/me", tampered));

        JwtEncoder otherEncoder = NimbusJwtEncoder.withSecretKey(
                new SecretKeySpec(new byte[32], "HmacSHA256")).algorithm(MacAlgorithm.HS256).build();
        String otherKeyToken = encode(otherEncoder, claims(first.user().id()).build());
        assertUnauthorized(get("/api/me", otherKeyToken));
    }

    @Test
    void expiredOrWrongContextTokenReturns401() throws Exception {
        Account account = registerAndLogin();
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);

        assertUnauthorized(get("/api/me", signedToken(account.user().id(), claims ->
                claims.issuedAt(now.minusSeconds(3600)).expiresAt(now.minusSeconds(60)))));
        assertUnauthorized(get("/api/me", signedToken(account.user().id(), claims -> claims.issuer("kita-sistema"))));
        assertUnauthorized(get("/api/me", signedToken(account.user().id(), claims -> claims.audience(List.of("kitas-api")))));
        assertUnauthorized(get("/api/me", signedToken(account.user().id(), claims -> claims.notBefore(now.plusSeconds(60)))));
    }

    @Test
    void tokenInUrlDoesNotAuthenticate() throws Exception {
        Account account = registerAndLogin();

        assertUnauthorized(get("/api/me?access_token=" + account.login().accessToken(), null));
    }

    @Test
    void signedTokenForNonexistentAccountReturns401() throws Exception {
        assertFalse(userRepository.existsById(Long.MAX_VALUE));
        String token = encode(encoder, claims(Long.MAX_VALUE).build());

        assertUnauthorized(get("/api/me", token));
    }

    @Test
    void legacySessionDoesNotAuthenticateMeButLibraryStillWorks() throws Exception {
        HttpResponse<String> selected = post("/api/demo/select-user", "profile=A", "application/x-www-form-urlencoded");
        assertEquals(200, selected.statusCode());
        assertFalse(cookies.getCookieStore().getCookies().isEmpty());

        HttpResponse<String> library = get("/api/songs", null);
        assertEquals(200, library.statusCode());
        assertFalse(jsonMapper.readTree(library.body()).isEmpty());
        assertUnauthorized(get("/api/me", null));
    }

    @Test
    void staticPageAndResourcesRemainPublic() throws Exception {
        HttpResponse<String> page = getWithAuthorization("/", null, "text/html");
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("registration-form"));
        assertEquals(200, getWithAuthorization("/app.js", null, "*/*").statusCode());
        assertEquals(200, getWithAuthorization("/style.css", null, "*/*").statusCode());
    }

    @Test
    void unlistedApiPathsRequireAuthentication() throws Exception {
        assertUnauthorized(get("/api/workspaces/1", null));
        assertUnauthorized(get("/api/nezinomas-kelias", null));
    }

    @Test
    void existingTranspositionFormsRemainPublic() throws Exception {
        HttpResponse<String> byStep = post("/api/transpose", "progression=C+Am+F+G&steps=4",
                "application/x-www-form-urlencoded");
        HttpResponse<String> byKey = post("/api/transpose-by-key", "startKey=C&endKey=A&progression=C+Am+F+G",
                "application/x-www-form-urlencoded");

        assertEquals(200, byStep.statusCode());
        assertEquals("E C#m A B", byStep.body());
        assertEquals(200, byKey.statusCode());
        assertEquals("-3 pustoniai | A F#m D E", byKey.body());
    }

    private Account registerAndLogin() throws IOException, InterruptedException {
        String email = "me-api-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        HttpResponse<String> registration = post("/api/auth/register", jsonMapper.writeValueAsString(Map.of(
                "name", "Tapatybės API testas", "email", email, "password", PASSWORD, "instrument", "GUITAR")),
                "application/json");
        assertEquals(201, registration.statusCode());
        UserResponse user = jsonMapper.readValue(registration.body(), UserResponse.class);

        HttpResponse<String> login = post("/api/auth/login",
                jsonMapper.writeValueAsString(Map.of("email", email, "password", PASSWORD)), "application/json");
        assertEquals(200, login.statusCode());
        return new Account(user, jsonMapper.readValue(login.body(), LoginResponse.class));
    }

    private HttpResponse<String> get(String path, String token) throws IOException, InterruptedException {
        return getWithAuthorization(path, token == null ? null : "Bearer " + token, "application/json");
    }

    private HttpResponse<String> getWithAuthorization(String path, String authorization, String accept)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder().uri(uri(path)).timeout(Duration.ofSeconds(15))
                .header("Accept", accept).GET();
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> post(String path, String body, String contentType) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder().uri(uri(path)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", contentType).header("Accept", "*/*")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private String signedToken(Long userId, Consumer<JwtClaimsSet.Builder> changes) {
        JwtClaimsSet.Builder claims = claims(userId);
        changes.accept(claims);
        return encode(encoder, claims.build());
    }

    private JwtClaimsSet.Builder claims(Long userId) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return JwtClaimsSet.builder().issuer(JwtService.ISSUER).audience(List.of(JwtService.AUDIENCE))
                .subject(userId.toString()).issuedAt(now).expiresAt(now.plus(JwtService.TOKEN_LIFETIME));
    }

    private String encode(JwtEncoder tokenEncoder, JwtClaimsSet claims) {
        return tokenEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
    }

    private void assertUnauthorized(HttpResponse<String> response) {
        assertEquals(401, response.statusCode());
        assertJsonContentType(response);
        ApiError error = jsonMapper.readValue(response.body(), ApiError.class);
        assertEquals("UNAUTHORIZED", error.code());
        assertEquals("Prisijunkite arba pateikite galiojantį prieigos žetoną.", error.message());
        assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElseThrow());
        var json = jsonMapper.readTree(response.body());
        assertEquals(2, json.size());
        assertFalse(json.has("trace"));
        assertFalse(json.has("accessToken"));
        assertTrue(response.headers().firstValue("Location").isEmpty());
    }

    private void assertJsonContentType(HttpResponse<String> response) {
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
    }

    private RowCounts rowCounts() {
        return new RowCounts(userRepository.count(), workspaceRepository.count(), membershipRepository.count());
    }

    private record Account(UserResponse user, LoginResponse login) {
    }

    private record RowCounts(long users, long workspaces, long memberships) {
    }
}
