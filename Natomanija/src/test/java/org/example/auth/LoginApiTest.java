package org.example.auth;

import org.example.controller.ApiError;
import org.example.controller.AuthController;
import org.example.controller.AuthController.LoginRequest;
import org.example.controller.AuthController.LoginResponse;
import org.example.library.User;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginApiTest {

    private static final String PASSWORD = " ManoSlaptazodis! ";

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();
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
    void registeredUserReceivesValidBearerTokenWithoutCreatingMoreDataOrSession() throws Exception {
        UserResponse registered = registerAccount();
        RowCounts before = rowCounts();
        String originalHash = userRepository.findById(registered.id()).orElseThrow().getPasswordHash();

        HttpResponse<String> response = login(requestBody(
                "  " + registered.email().toUpperCase(Locale.ROOT) + "  ", PASSWORD));

        assertEquals(200, response.statusCode());
        assertJsonContentType(response);
        LoginResponse body = jsonMapper.readValue(response.body(), AuthController.LoginResponse.class);
        assertEquals("Bearer", body.tokenType());
        assertEquals(1800, body.expiresIn());
        assertNotNull(body.accessToken());
        assertFalse(body.accessToken().isBlank());
        assertEquals(registered.id(), jwtService.validateAndGetUserId(body.accessToken()));
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        assertEquals("no-cache", response.headers().firstValue("Pragma").orElseThrow());
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
        var json = jsonMapper.readTree(response.body());
        assertEquals(3, json.size());
        assertFalse(json.has("password"));
        assertFalse(json.has("passwordHash"));
        assertFalse(response.body().contains(PASSWORD));
        assertEquals(before, rowCounts());
        assertEquals(originalHash, userRepository.findById(registered.id()).orElseThrow().getPasswordHash());
    }

    @Test
    void wrongPasswordAndUnknownEmailReturnTheSame401WithoutToken() throws Exception {
        UserResponse registered = registerAccount();
        RowCounts before = rowCounts();

        HttpResponse<String> wrongPassword = login(requestBody(registered.email(), "KitasSlaptazodis!"));
        HttpResponse<String> unknownEmail = login(requestBody(uniqueEmail(), PASSWORD));

        assertError(wrongPassword, 401, "INVALID_CREDENTIALS");
        assertError(unknownEmail, 401, "INVALID_CREDENTIALS");
        assertEquals(wrongPassword.body(), unknownEmail.body());
        assertEquals("Neteisingas el. paštas arba slaptažodis.",
                jsonMapper.readValue(wrongPassword.body(), ApiError.class).message());
        assertEquals(before, rowCounts());
    }

    @Test
    void missingOrBlankCredentialsReturn401() throws Exception {
        UserResponse registered = registerAccount();
        RowCounts before = rowCounts();
        List<String> bodies = List.of(
                "{}",
                "{\"email\":null,\"password\":null}",
                jsonMapper.writeValueAsString(Map.of("email", registered.email())),
                jsonMapper.writeValueAsString(Map.of("password", PASSWORD)),
                requestBody("   ", PASSWORD),
                requestBody(registered.email(), ""),
                requestBody(registered.email(), "        ")
        );

        for (String body : bodies) {
            assertError(login(body), 401, "INVALID_CREDENTIALS");
        }
        assertEquals(before, rowCounts());
    }

    @Test
    void passwordSpacesRemainSignificantThroughHttp() throws Exception {
        UserResponse registered = registerAccount();

        assertError(login(requestBody(registered.email(), PASSWORD.trim())), 401, "INVALID_CREDENTIALS");
        HttpResponse<String> correct = login(requestBody(registered.email(), PASSWORD));

        assertEquals(200, correct.statusCode());
        LoginResponse body = jsonMapper.readValue(correct.body(), AuthController.LoginResponse.class);
        assertEquals(registered.id(), jwtService.validateAndGetUserId(body.accessToken()));
    }

    @Test
    void legacyAccountWithoutPasswordHashReturns401() throws Exception {
        String email = uniqueEmail();
        userRepository.saveAndFlush(new User("Seno formato paskyra", email, null, null));
        RowCounts before = rowCounts();

        assertError(login(requestBody(email, PASSWORD)), 401, "INVALID_CREDENTIALS");

        assertEquals(before, rowCounts());
    }

    @Test
    void malformedNullOrMissingJsonReturns400WithoutEchoingTheRequest() throws Exception {
        RowCounts before = rowCounts();

        for (String body : List.of("{\"password\":\"" + PASSWORD + "\",", "null", "")) {
            assertError(login(body), 400, "INVALID_REQUEST");
        }
        assertEquals(before, rowCounts());
    }

    @Test
    void invalidFieldTypeReturns400() throws Exception {
        RowCounts before = rowCounts();
        String body = jsonMapper.writeValueAsString(Map.of(
                "email", Map.of("netinkamas", true), "password", PASSWORD));

        assertError(login(body), 400, "INVALID_REQUEST");

        assertEquals(before, rowCounts());
    }

    @Test
    void unsupportedContentTypeReturns415() throws Exception {
        RowCounts before = rowCounts();

        HttpResponse<String> response = post("/api/auth/login", requestBody(uniqueEmail(), PASSWORD), "text/plain");

        assertError(response, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertEquals(before, rowCounts());
    }

    @Test
    void dtoStringRepresentationsHidePasswordsAndAccessTokens() throws Exception {
        UserResponse registered = registerAccount();
        LoginRequest request = new AuthController.LoginRequest(registered.email(), PASSWORD);
        HttpResponse<String> httpResponse = login(jsonMapper.writeValueAsString(request));
        assertEquals(200, httpResponse.statusCode());
        LoginResponse response = jsonMapper.readValue(httpResponse.body(), LoginResponse.class);

        assertFalse(request.toString().contains(PASSWORD));
        assertTrue(request.toString().contains("[REDACTED]"));
        assertFalse(response.toString().contains(response.accessToken()));
        assertTrue(response.toString().contains("[REDACTED]"));
    }

    private UserResponse registerAccount() throws IOException, InterruptedException {
        String body = jsonMapper.writeValueAsString(Map.of(
                "name", "Prisijungimo API testas", "email", uniqueEmail(), "password", PASSWORD));
        HttpResponse<String> response = post("/api/auth/register", body, "application/json");
        assertEquals(201, response.statusCode());
        return jsonMapper.readValue(response.body(), UserResponse.class);
    }

    private String requestBody(String email, String password) {
        return jsonMapper.writeValueAsString(Map.of("email", email, "password", password));
    }

    private HttpResponse<String> login(String body) throws IOException, InterruptedException {
        return post("/api/auth/login", body, "application/json");
    }

    private HttpResponse<String> post(String path, String body, String contentType) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", contentType)
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode());
        assertJsonContentType(response);
        ApiError error = jsonMapper.readValue(response.body(), ApiError.class);
        assertEquals(code, error.code());
        assertNotNull(error.message());
        assertFalse(error.message().isBlank());
        var json = jsonMapper.readTree(response.body());
        assertFalse(json.has("accessToken"));
        assertFalse(json.has("password"));
        assertFalse(json.has("passwordHash"));
        assertFalse(json.has("trace"));
        assertFalse(response.body().contains(PASSWORD));
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
    }

    private void assertJsonContentType(HttpResponse<String> response) {
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
    }

    private String uniqueEmail() {
        String email = "login-api-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        return email;
    }

    private RowCounts rowCounts() {
        return new RowCounts(userRepository.count(), workspaceRepository.count(), membershipRepository.count());
    }

    private record RowCounts(long users, long workspaces, long memberships) {
    }
}
