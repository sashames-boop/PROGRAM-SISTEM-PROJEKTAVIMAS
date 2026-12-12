package org.example.auth;

import org.example.controller.ApiError;
import org.example.library.User;
import org.example.library.UserRepository;
import org.example.workspace.OutputNotation;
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
class RegistrationApiTest {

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
    private PasswordService passwordService;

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
    void validRequestCreatesAccountAndReturns201WithoutPasswordData() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> response = post(requestBody(
                "  Muzikantas  ", "  " + email.toUpperCase(Locale.ROOT) + "  ", PASSWORD));

        assertEquals(201, response.statusCode());
        assertJsonContentType(response);
        UserResponse userResponse = jsonMapper.readValue(response.body(), UserResponse.class);
        assertNotNull(userResponse.id());
        assertEquals("Muzikantas", userResponse.name());
        assertEquals(email, userResponse.email());
        assertNull(userResponse.instrument());
        var json = jsonMapper.readTree(response.body());
        assertFalse(json.has("password"));
        assertFalse(json.has("passwordHash"));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            User stored = userRepository.findByEmail(email).orElseThrow();
            assertEquals(userResponse.id(), stored.getId());
            assertTrue(passwordService.matches(PASSWORD, stored.getPasswordHash()));
            List<WorkspaceMembership> memberships = membershipRepository.findAllByUser_Id(stored.getId());
            assertEquals(1, memberships.size());
            WorkspaceMembership membership = memberships.getFirst();
            assertEquals(WorkspaceRole.OWNER, membership.getRole());
            assertEquals(OutputNotation.SHARPS, membership.getWorkspace().getNotation());
        });
    }

    @Test
    void duplicateEmailReturns409WithoutCreatingAnotherWorkspace() throws Exception {
        String email = uniqueEmail();
        assertEquals(201, post(requestBody("Muzikantas", email, PASSWORD)).statusCode());
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(requestBody(
                "Kitas", "  " + email.toUpperCase(Locale.ROOT) + "  ", PASSWORD));

        assertError(response, 409, "EMAIL_ALREADY_USED");
        assertEquals(before, rowCounts());
    }

    @Test
    void invalidEmailReturns400WithoutCreatingData() throws Exception {
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(requestBody("Muzikantas", "ne-el-pastas", PASSWORD));

        assertError(response, 400, "VALIDATION_ERROR");
        assertEquals(before, rowCounts());
    }

    @Test
    void shortPasswordReturns400WithoutCreatingData() throws Exception {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(requestBody("Muzikantas", email, "trumpas"));

        assertError(response, 400, "VALIDATION_ERROR");
        assertFalse(response.body().contains("trumpas"));
        assertEquals(before, rowCounts());
    }

    @Test
    void missingNameReturns400WithoutCreatingData() throws Exception {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(jsonMapper.writeValueAsString(
                Map.of("email", email, "password", PASSWORD)));

        assertError(response, 400, "VALIDATION_ERROR");
        assertEquals(before, rowCounts());
    }

    @Test
    void malformedJsonReturns400WithoutEchoingTheRequest() throws Exception {
        RowCounts before = rowCounts();

        HttpResponse<String> response = post("{\"password\":\"" + PASSWORD + "\",");

        assertError(response, 400, "INVALID_REQUEST");
        assertEquals(before, rowCounts());
    }

    @Test
    void unknownInstrumentReturns400WithoutCreatingData() throws Exception {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(jsonMapper.writeValueAsString(Map.of(
                "name", "Muzikantas", "email", email,
                "password", PASSWORD, "instrument", "CELLO")));

        assertError(response, 400, "INVALID_REQUEST");
        assertEquals(before, rowCounts());
    }

    @Test
    void nullJsonBodyReturns400() throws Exception {
        RowCounts before = rowCounts();

        HttpResponse<String> response = post("null");

        assertError(response, 400, "INVALID_REQUEST");
        assertEquals(before, rowCounts());
    }

    @Test
    void unsupportedContentTypeReturns415() throws Exception {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        HttpResponse<String> response = post(requestBody("Muzikantas", email, PASSWORD), "text/plain");

        assertError(response, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertEquals(before, rowCounts());
    }

    private String requestBody(String name, String email, String password) {
        return jsonMapper.writeValueAsString(Map.of("name", name, "email", email, "password", password));
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        return post(body, "application/json");
    }

    private HttpResponse<String> post(String body, String contentType) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/auth/register"))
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
        assertFalse(response.body().contains(PASSWORD));
        assertFalse(jsonMapper.readTree(response.body()).has("trace"));
    }

    private void assertJsonContentType(HttpResponse<String> response) {
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
    }

    private String uniqueEmail() {
        String email = "registration-api-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        return email;
    }

    private RowCounts rowCounts() {
        return new RowCounts(userRepository.count(), workspaceRepository.count(), membershipRepository.count());
    }

    private record RowCounts(long users, long workspaces, long memberships) {
    }
}
