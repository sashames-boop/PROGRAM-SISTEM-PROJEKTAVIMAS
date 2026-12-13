package org.example.workspace;

import org.example.auth.UserResponse;
import org.example.controller.ApiError;
import org.example.controller.AuthController;
import org.example.controller.AuthController.LoginResponse;
import org.example.library.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WorkspaceLibraryApiTest {
    private static final String PASSWORD = "BibliotekosTestas!";
    @LocalServerPort private int port;
    @Autowired private UserRepository users;
    @Autowired private SongRepository songs;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;
    @Autowired private WorkspaceService workspaceService;
    @Autowired private LearningProgressRepository progress;
    @Autowired private PlatformTransactionManager transactions;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void cleanup() {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                List<User> accounts = testEmails.stream().map(email -> users.findByEmail(email).orElse(null))
                        .filter(Objects::nonNull).toList();
                List<Workspace> owned = accounts.stream().flatMap(user -> memberships.findAllByUser_Id(user.getId()).stream())
                        .filter(member -> member.getRole() == WorkspaceRole.OWNER).map(WorkspaceMembership::getWorkspace).toList();
                for (Workspace workspace : owned) {
                    songs.deleteAll(songs.search(workspace.getId(), ""));
                    songs.flush();
                    memberships.deleteAll(memberships.findAllByWorkspace_IdOrderById(workspace.getId()));
                }
                memberships.flush();
                workspaces.deleteAll(owned);
                workspaces.flush();
                users.deleteAll(accounts);
            });
        } finally {
            client.close();
        }
    }

    @Test
    void listsOnlyOwnAndSharedWorkspacesWithActualRole() throws Exception {
        Account owner = account();
        Account reader = account();
        Account stranger = account();
        share(owner, reader);

        JsonNode available = tree(send("GET", "/api/workspaces?userId=" + stranger.user().id(), reader, null), 200);
        assertEquals(2, available.size());
        assertEquals(reader.workspaceId(), available.get(0).get("id").asLong());
        assertEquals("OWNER", available.get(0).get("role").asText());
        assertEquals(owner.workspaceId(), available.get(1).get("id").asLong());
        assertEquals("READER", available.get(1).get("role").asText());
        assertEquals(1, tree(send("GET", "/api/workspaces", stranger, null), 200).size());
        assertError(send("GET", base(owner), stranger, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("GET", "/api/workspaces/" + Long.MAX_VALUE, owner, null), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    void allLibraryAndSharingOperationsRequireJwt() throws Exception {
        String base = "/api/workspaces/1";
        for (String path : List.of("/api/workspaces", base, base + "/songs", base + "/songs/1", base + "/members")) {
            assertError(send("GET", path, null, null), 401, "UNAUTHORIZED");
        }
        for (String path : List.of(base + "/songs", base + "/members", base + "/transpose",
                base + "/transpose-by-key", base + "/songs/1/transpose", base + "/songs/1/transpose-preferred")) {
            assertError(send("POST", path, null, Map.of()), 401, "UNAUTHORIZED");
        }
        assertError(send("PUT", base + "/songs/1", null, Map.of()), 401, "UNAUTHORIZED");
        assertError(send("PUT", base + "/songs/1/progress", null, Map.of("status", "LEARNING")), 401, "UNAUTHORIZED");
        assertError(send("DELETE", base + "/songs/1/progress", null, null), 401, "UNAUTHORIZED");
        assertError(send("PATCH", base, null, Map.of("name", "Pakeistas")), 401, "UNAUTHORIZED");
        assertError(send("PATCH", base, null, Map.of("preferredKeys", List.of("D"))), 401, "UNAUTHORIZED");
        assertError(send("DELETE", base + "/songs/1", null, null), 401, "UNAUTHORIZED");
        assertError(send("DELETE", base + "/members/1", null, null), 401, "UNAUTHORIZED");
    }

    @Test
    void ownerCanSaveNameAndNotationTogetherAndImmediatelyUseThemForTransposition() throws Exception {
        Account owner = account();
        Account other = account();
        SongResponse original = create(owner, Map.of("title", "Originalas", "originalKey", "C", "progression", "C Am F G"));

        JsonNode updated = tree(send("PATCH", base(owner), owner,
                Map.of("name", "  Gitaros biblioteka  ", "outputNotation", "FLATS")), 200);
        assertEquals("Gitaros biblioteka", updated.get("name").asText());
        assertEquals("FLATS", updated.get("outputNotation").asText());
        assertEquals("OWNER", updated.get("role").asText());
        assertEquals(updated, tree(send("GET", base(owner), owner, null), 200));
        assertEquals(updated, tree(send("GET", "/api/workspaces", owner, null), 200).get(0));

        JsonNode result = tree(send("POST", base(owner) + "/songs/" + original.id() + "/transpose", owner,
                Map.of("endKey", "Db")), 200);
        assertEquals("Db Bbm Gb Ab", result.get("progression").asText());
        assertEquals("FLATS", result.get("notation").asText());
        assertEquals(original, json.readValue(sendOk("GET", base(owner) + "/songs/" + original.id(), owner, null, 200), SongResponse.class));

        JsonNode untouched = tree(send("GET", base(other), other, null), 200);
        assertEquals("Mano biblioteka", untouched.get("name").asText());
        assertEquals("SHARPS", untouched.get("outputNotation").asText());
    }

    @Test
    void partialSettingsPatchLeavesMissingAndNullFieldsUnchanged() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner, Map.of("name", "Gitaros biblioteka"), 200);

        JsonNode notationOnly = tree(send("PATCH", base(owner), owner, Map.of("outputNotation", "FLATS")), 200);
        assertEquals("Gitaros biblioteka", notationOnly.get("name").asText());
        assertEquals("FLATS", notationOnly.get("outputNotation").asText());

        JsonNode nameOnly = tree(send("PATCH", base(owner), owner, Map.of("name", "Naujas pavadinimas")), 200);
        assertEquals("FLATS", nameOnly.get("outputNotation").asText());

        Map<String, Object> nullable = new HashMap<>();
        nullable.put("name", null);
        nullable.put("outputNotation", "SHARPS");
        JsonNode unchangedName = tree(send("PATCH", base(owner), owner, nullable), 200);
        assertEquals("Naujas pavadinimas", unchangedName.get("name").asText());
        assertEquals("SHARPS", unchangedName.get("outputNotation").asText());

        nullable.put("name", "Dar vienas pavadinimas");
        nullable.put("outputNotation", null);
        JsonNode unchangedNotation = tree(send("PATCH", base(owner), owner, nullable), 200);
        assertEquals("Dar vienas pavadinimas", unchangedNotation.get("name").asText());
        assertEquals("SHARPS", unchangedNotation.get("outputNotation").asText());
        assertEquals(unchangedNotation, tree(send("GET", base(owner), owner, null), 200));
    }

    @Test
    void invalidCombinedSettingsNeverSaveOnlyOneField() throws Exception {
        Account owner = account();
        JsonNode before = tree(send("GET", base(owner), owner, null), 200);
        for (String invalidName : List.of(" ", "a".repeat(101))) {
            assertError(send("PATCH", base(owner), owner,
                    Map.of("name", invalidName, "outputNotation", "FLATS")), 400, "VALIDATION_ERROR");
            assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
        }
        for (Object invalidNotation : List.of("NEZINOMA", "flats", "", 0, 1, true, Map.of(), List.of("FLATS"))) {
            assertError(send("PATCH", base(owner), owner,
                    Map.of("name", "Negali išsisaugoti", "outputNotation", invalidNotation)), 400, "INVALID_REQUEST");
            assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
        }
    }

    @Test
    void combinedSettingsRequireOwnershipAndReaderCanSeeOwnersSavedChanges() throws Exception {
        Account owner = account();
        Account reader = account();
        Account stranger = account();
        share(owner, reader);
        Map<String, Object> settings = Map.of("name", "Bendrinama biblioteka", "outputNotation", "FLATS");

        assertError(send("PATCH", base(owner), reader, settings), 403, "FORBIDDEN");
        assertError(send("PATCH", base(owner), stranger, settings), 404, "WORKSPACE_NOT_FOUND");
        assertEquals("Mano biblioteka", tree(send("GET", base(owner), owner, null), 200).get("name").asText());
        sendOk("PATCH", base(owner), owner, settings, 200);

        JsonNode shared = tree(send("GET", base(owner), reader, null), 200);
        assertEquals("Bendrinama biblioteka", shared.get("name").asText());
        assertEquals("FLATS", shared.get("outputNotation").asText());
        assertEquals("READER", shared.get("role").asText());
    }

    @Test
    void emptySettingsOrOnlyUnsupportedFieldsAreRejected() throws Exception {
        Account owner = account();
        JsonNode before = tree(send("GET", base(owner), owner, null), 200);
        for (Map<String, Object> request : List.<Map<String, Object>>of(Map.of(),
                Collections.singletonMap("name", null), Collections.singletonMap("outputNotation", null),
                Collections.singletonMap("preferredKeys", null), Map.of("role", "OWNER"))) {
            assertError(send("PATCH", base(owner), owner, request), 400, "VALIDATION_ERROR");
        }
        assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
    }

    @Test
    void ownerCanRenameWorkspaceThroughHttpWithoutChangingOtherWorkspaceOrNotation() throws Exception {
        Account owner = account();
        Account other = account();

        HttpResponse<String> response = send("PATCH", base(owner), owner, Map.of("name", "  Gitaros kūriniai  "));
        JsonNode updated = tree(response, 200);
        assertEquals(5, updated.size());
        assertEquals(json.readTree("[]"), updated.get("preferredKeys"));
        assertEquals(owner.workspaceId(), updated.get("id").asLong());
        assertEquals("Gitaros kūriniai", updated.get("name").asText());
        assertEquals("OWNER", updated.get("role").asText());
        assertEquals("SHARPS", updated.get("outputNotation").asText());
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());

        assertEquals(updated, tree(send("GET", base(owner), owner, null), 200));
        assertEquals(updated, tree(send("GET", "/api/workspaces", owner, null), 200).get(0));
        assertEquals("Mano biblioteka", tree(send("GET", base(other), other, null), 200).get("name").asText());
    }

    @Test
    void ownerCanSaveAllSettingsTogetherAndReadCanonicalKeysFromBothEndpoints() throws Exception {
        Account owner = account();
        Account other = account();
        SongResponse original = create(owner, Map.of("title", "Originalas", "originalKey", "C", "progression", "C Am F G"));

        JsonNode updated = tree(send("PATCH", base(owner), owner,
                Map.of("name", "  Gitaros biblioteka  ", "outputNotation", "FLATS",
                        "preferredKeys", List.of(" Db ", "C#", "G", "Am", "B♭m", "A#m"))), 200);

        assertEquals("Gitaros biblioteka", updated.get("name").asText());
        assertEquals("FLATS", updated.get("outputNotation").asText());
        assertEquals(json.readTree("[\"A#m\",\"Am\",\"C#\",\"G\"]"), updated.get("preferredKeys"));
        assertEquals(updated, tree(send("GET", base(owner), owner, null), 200));
        assertEquals(updated, tree(send("GET", "/api/workspaces", owner, null), 200).get(0));
        assertEquals(original, json.readValue(sendOk("GET", base(owner) + "/songs/" + original.id(), owner, null, 200), SongResponse.class));
        JsonNode untouched = tree(send("GET", base(other), other, null), 200);
        assertEquals("Mano biblioteka", untouched.get("name").asText());
        assertEquals("SHARPS", untouched.get("outputNotation").asText());
        assertEquals(json.readTree("[]"), untouched.get("preferredKeys"));
    }

    @Test
    void preferredKeysOnlyPatchReplacesKeysAndEmptyArrayClearsThem() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner,
                Map.of("name", "Mano kūriniai", "outputNotation", "FLATS", "preferredKeys", List.of("D", "Am")), 200);

        JsonNode replaced = tree(send("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("G"))), 200);
        assertEquals(json.readTree("[\"G\"]"), replaced.get("preferredKeys"));
        assertEquals("Mano kūriniai", replaced.get("name").asText());
        assertEquals("FLATS", replaced.get("outputNotation").asText());

        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of()), 200);
        JsonNode cleared = tree(send("GET", base(owner), owner, null), 200);
        assertEquals(json.readTree("[]"), cleared.get("preferredKeys"));
        assertEquals("Mano kūriniai", cleared.get("name").asText());
        assertEquals("FLATS", cleared.get("outputNotation").asText());
    }

    @Test
    void missingOrNullPreferredKeysPreserveSavedSelection() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("D", "Bm")), 200);
        JsonNode renamed = tree(send("PATCH", base(owner), owner, Map.of("name", "Naujas pavadinimas")), 200);
        assertEquals(json.readTree("[\"Bm\",\"D\"]"), renamed.get("preferredKeys"));

        Map<String, Object> nullable = new HashMap<>();
        nullable.put("preferredKeys", null);
        nullable.put("outputNotation", "FLATS");
        JsonNode changed = tree(send("PATCH", base(owner), owner, nullable), 200);
        assertEquals(renamed.get("preferredKeys"), changed.get("preferredKeys"));
        assertEquals("Naujas pavadinimas", changed.get("name").asText());
        assertEquals("FLATS", changed.get("outputNotation").asText());

        assertError(send("PATCH", base(owner), owner, Collections.singletonMap("preferredKeys", null)), 400, "VALIDATION_ERROR");
        assertEquals(changed, tree(send("GET", base(owner), owner, null), 200));
    }

    @Test
    void invalidPreferredKeysNeverPartiallySaveAnyOfTheThreeSettings() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner,
                Map.of("name", "Pradinis", "outputNotation", "FLATS", "preferredKeys", List.of("G", "Am")), 200);
        JsonNode before = tree(send("GET", base(owner), owner, null), 200);

        for (String invalid : Arrays.asList(null, "", " \t ", "H", "C7", "C/G", "C D", "Am G", "C##", "a".repeat(100))) {
            assertError(send("PATCH", base(owner), owner,
                    Map.of("name", "Negali išsisaugoti", "outputNotation", "SHARPS", "preferredKeys", Arrays.asList("D", invalid))),
                    400, "VALIDATION_ERROR");
            assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
        }
        assertError(send("PATCH", base(owner), owner,
                Map.of("name", " ", "outputNotation", "SHARPS", "preferredKeys", List.of("D"))), 400, "VALIDATION_ERROR");
        assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
        assertError(send("PATCH", base(owner), owner,
                Map.of("name", "Negali išsisaugoti", "outputNotation", "UNKNOWN", "preferredKeys", List.of("D"))), 400, "INVALID_REQUEST");
        assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
    }

    @Test
    void malformedPreferredKeysJsonIsRejectedWithoutChangingSettings() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("D")), 200);
        JsonNode before = tree(send("GET", base(owner), owner, null), 200);
        for (Object invalid : List.of("D", 1, true, Map.of("key", "D"), List.of(List.of("D")), List.of(Map.of("key", "D")))) {
            assertError(send("PATCH", base(owner), owner,
                    Map.of("name", "Negali išsisaugoti", "preferredKeys", invalid)), 400, "INVALID_REQUEST");
            assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
        }
        HttpResponse<String> numeric = send("PATCH", base(owner), owner, Map.of("preferredKeys", List.of(1)));
        assertEquals(400, numeric.statusCode(), numeric.body());
        assertEquals(before, tree(send("GET", base(owner), owner, null), 200));
    }

    @Test
    void preferredKeysApiEnforcesMembershipAndKeepsPersonalSelectionsSeparate() throws Exception {
        Account owner = account();
        Account reader = account();
        Account stranger = account();
        MemberResponse member = share(owner, reader);
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("G", "Am")), 200);

        Map<String, Object> change = Map.of("preferredKeys", List.of("D", "Bm"));
        assertError(send("PATCH", base(owner), reader, change), 403, "FORBIDDEN");
        assertError(send("PATCH", base(owner) + "?userId=" + owner.user().id(), stranger, change), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("PATCH", "/api/workspaces/" + Long.MAX_VALUE, owner, change), 404, "WORKSPACE_NOT_FOUND");
        sendOk("PATCH", base(reader), reader, change, 200);

        JsonNode shared = tree(send("GET", base(owner), reader, null), 200);
        assertEquals("READER", shared.get("role").asText());
        assertEquals(json.readTree("[\"Am\",\"G\"]"), shared.get("preferredKeys"));
        assertEquals(json.readTree("[\"Bm\",\"D\"]"), tree(send("GET", base(reader), reader, null), 200).get("preferredKeys"));
        JsonNode available = tree(send("GET", "/api/workspaces", reader, null), 200);
        assertEquals(json.readTree("[\"Bm\",\"D\"]"), available.get(0).get("preferredKeys"));
        assertEquals(shared, available.get(1));

        sendOk("DELETE", base(owner) + "/members/" + member.membershipId(), owner, null, 204);
        assertError(send("PATCH", base(owner), reader, change), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("GET", base(owner), reader, null), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    void readerCannotRenameSharedWorkspaceEvenWhenTheyOwnAnotherWorkspace() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);

        assertError(send("PATCH", base(owner), reader, Map.of("name", "Skaitytojo pakeitimas")), 403, "FORBIDDEN");
        assertEquals("Mano biblioteka", tree(send("GET", base(owner), owner, null), 200).get("name").asText());

        sendOk("PATCH", base(owner), owner, Map.of("name", "Bendrinama biblioteka"), 200);
        JsonNode shared = tree(send("GET", base(owner), reader, null), 200);
        assertEquals("Bendrinama biblioteka", shared.get("name").asText());
        assertEquals("READER", shared.get("role").asText());
    }

    @Test
    void nonMemberCannotRenameAnotherWorkspaceBySpoofingUserId() throws Exception {
        Account owner = account();
        Account stranger = account();

        assertError(send("PATCH", base(owner) + "?userId=" + owner.user().id(), stranger,
                Map.of("name", "Svetimas pakeitimas")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("PATCH", "/api/workspaces/" + Long.MAX_VALUE, owner,
                Map.of("name", "Nerasta")), 404, "WORKSPACE_NOT_FOUND");
        assertEquals("Mano biblioteka", tree(send("GET", base(owner), owner, null), 200).get("name").asText());
    }

    @Test
    void missingBlankOrTooLongNameReturns400WithoutUpdatingWorkspace() throws Exception {
        Account owner = account();
        for (Map<String, Object> body : List.<Map<String, Object>>of(Map.of(),
                Collections.singletonMap("name", null), Map.of("name", ""), Map.of("name", " \t "),
                Map.of("name", "a".repeat(101)))) {
            assertError(send("PATCH", base(owner), owner, body), 400, "VALIDATION_ERROR");
        }
        assertEquals("Mano biblioteka", tree(send("GET", base(owner), owner, null), 200).get("name").asText());
    }

    @Test
    void renameAcceptsOneAndOneHundredCharacterNamesAfterTrimming() throws Exception {
        Account owner = account();
        String longest = "a".repeat(100);
        assertEquals(longest, tree(send("PATCH", base(owner), owner, Map.of("name", " " + longest + " ")), 200)
                .get("name").asText());
        assertEquals(longest, tree(send("GET", base(owner), owner, null), 200).get("name").asText());
        assertEquals("X", tree(send("PATCH", base(owner), owner, Map.of("name", " X ")), 200).get("name").asText());
    }

    @Test
    void renameRejectsInvalidJsonFieldTypesAndUnsupportedContentType() throws Exception {
        Account owner = account();
        for (String body : List.of("{", "null", "", "{\"name\":{}}", "{\"name\":[]}")) {
            HttpRequest request = HttpRequest.newBuilder(uri(base(owner)))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + owner.token()).header("Content-Type", "application/json")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build();
            assertError(client.send(request, HttpResponse.BodyHandlers.ofString()), 400, "INVALID_REQUEST");
        }
        HttpRequest plain = HttpRequest.newBuilder(uri(base(owner)))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + owner.token()).header("Content-Type", "text/plain")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("name=Biblioteka")).build();
        assertError(client.send(plain, HttpResponse.BodyHandlers.ofString()), 415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(send("PATCH", "/api/workspaces/ne-skaicius", owner,
                Map.of("name", "Pavadinimas")), 400, "INVALID_REQUEST");
        assertEquals("Mano biblioteka", tree(send("GET", base(owner), owner, null), 200).get("name").asText());
    }

    @Test
    void ownerCanCreateTitleOnlyThenEditAllMetadataAndClearOptionalFields() throws Exception {
        Account owner = account();
        SongResponse created = create(owner, Map.of("title", "  Naujas kūrinys  "));
        assertEquals("Naujas kūrinys", created.title());
        assertNull(created.originalKey());
        assertNull(created.progression());
        assertFalse(created.hasScore());
        assertEquals(owner.workspaceId(), created.workspaceId());
        String path = base(owner) + "/songs/" + created.id();

        SongResponse updated = json.readValue(sendOk("PUT", path, owner, Map.of(
                "title", "Pataisytas", "artist", "  Autorius  ", "originalKey", "Db",
                "progression", " Db  Bbm Gb Ab ", "bpm", 120), 200), SongResponse.class);
        assertEquals("Autorius", updated.artist());
        assertEquals("C#", updated.originalKey());
        assertEquals("C# A#m F# G#", updated.progression());
        assertEquals(120, updated.bpm());

        JsonNode cleared = tree(send("PUT", path, owner, Map.of("title", "Tik pavadinimas")), 200);
        for (String field : List.of("artist", "originalKey", "progression", "bpm")) assertTrue(cleared.get(field).isNull());
        JsonNode publicDto = tree(send("GET", path, owner, null), 200);
        assertFalse(publicDto.has("workspace"));
        assertFalse(publicDto.has("userId"));
        assertFalse(publicDto.has("scoreStorageKey"));
        assertFalse(publicDto.has("passwordHash"));
    }

    @Test
    void readerCanReadAndTransposeButCannotModifyOrManageMemberships() throws Exception {
        Account owner = account();
        Account reader = account();
        MemberResponse member = share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Bendras", "originalKey", "C", "progression", "C Am F G"));
        String path = base(owner) + "/songs/" + song.id();
        assertEquals(1, tree(send("GET", base(owner) + "/songs", reader, null), 200).size());
        assertEquals(song.id(), tree(send("GET", path, reader, null), 200).get("id").asLong());
        assertEquals("E C#m A B", tree(send("POST", path + "/transpose", reader, Map.of("endKey", "E")), 200).get("progression").asText());
        assertError(send("POST", base(owner) + "/songs", reader, Map.of("title", "Neleistinas")), 403, "FORBIDDEN");
        assertError(send("PUT", path, reader, Map.of("title", "Neleistinas")), 403, "FORBIDDEN");
        assertError(send("DELETE", path, reader, null), 403, "FORBIDDEN");
        assertError(send("GET", base(owner) + "/members", reader, null), 403, "FORBIDDEN");
        assertError(send("POST", base(owner) + "/members", reader, Map.of("email", owner.user().email())), 403, "FORBIDDEN");
        assertError(send("DELETE", base(owner) + "/members/" + member.membershipId(), reader, null), 403, "FORBIDDEN");
        assertEquals("Bendras", tree(send("GET", path, owner, null), 200).get("title").asText());
    }

    @Test
    void songIdCannotBeUsedThroughAnotherAccessibleWorkspace() throws Exception {
        Account first = account();
        Account second = account();
        share(first, second);
        SongResponse song = create(first, Map.of("title", "Pirmo erdvėje", "originalKey", "C", "progression", "C G"));
        String wrong = base(second) + "/songs/" + song.id();
        assertError(send("GET", wrong, second, null), 404, "SONG_NOT_FOUND");
        assertError(send("PUT", wrong, second, Map.of("title", "Pakeista")), 404, "SONG_NOT_FOUND");
        assertError(send("DELETE", wrong, second, null), 404, "SONG_NOT_FOUND");
        assertError(send("POST", wrong + "/transpose", second, Map.of("endKey", "D")), 404, "SONG_NOT_FOUND");
        assertEquals(0, tree(send("GET", base(second) + "/songs", second, null), 200).size());
    }

    @Test
    void nonMemberCannotReadWriteSearchOrTransposeEvenWithKnownIds() throws Exception {
        Account owner = account();
        Account other = account();
        SongResponse song = create(owner, Map.of("title", "Privatus"));
        String path = base(owner) + "/songs/" + song.id();
        assertError(send("GET", base(owner) + "/songs?q=Privatus&userId=" + owner.user().id(), other, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("GET", path, other, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("POST", base(owner) + "/songs", other, Map.of("title", "Naujas")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("PUT", path, other, Map.of("title", "Naujas")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("DELETE", path, other, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("POST", base(owner) + "/transpose", other, Map.of("progression", "C", "steps", 1)), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("POST", base(owner) + "/transpose-by-key", other, Map.of("progression", "C", "startKey", "C", "endKey", "D")), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    void revocationImmediatelyBlocksPreviouslyIssuedReaderToken() throws Exception {
        Account owner = account();
        Account reader = account();
        MemberResponse membership = share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Buvo bendras", "originalKey", "C", "progression", "C G"));
        String path = base(owner) + "/songs/" + song.id();
        assertEquals(200, send("GET", path, reader, null).statusCode());
        assertEquals(204, send("DELETE", base(owner) + "/members/" + membership.membershipId(), owner, null).statusCode());
        assertError(send("GET", path, reader, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("PATCH", base(owner), reader, Map.of("name", "Nebegalima")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("POST", path + "/transpose", reader, Map.of("endKey", "D")), 404, "WORKSPACE_NOT_FOUND");
        assertEquals(1, tree(send("GET", "/api/workspaces", reader, null), 200).size());
        assertEquals(200, send("GET", "/api/me", reader, null).statusCode());
        share(owner, reader);
        assertEquals(200, send("GET", path, reader, null).statusCode());
    }

    @Test
    void sharingNormalizesEmailPreventsDuplicatesAndProtectsOwner() throws Exception {
        Account owner = account();
        Account reader = account();
        MemberResponse member = json.readValue(sendOk("POST", base(owner) + "/members", owner,
                Map.of("email", " " + reader.user().email().toUpperCase(Locale.ROOT) + " "), 201), MemberResponse.class);
        assertEquals(WorkspaceRole.READER, member.role());
        assertError(send("POST", base(owner) + "/members", owner, Map.of("email", reader.user().email())), 409, "MEMBERSHIP_EXISTS");
        assertError(send("POST", base(owner) + "/members", owner, Map.of("email", owner.user().email())), 409, "MEMBERSHIP_EXISTS");
        JsonNode members = tree(send("GET", base(owner) + "/members", owner, null), 200);
        assertEquals(2, members.size());
        Long ownerMembership = members.get(0).get("membershipId").asLong();
        assertError(send("DELETE", base(owner) + "/members/" + ownerMembership, owner, null), 409, "OWNER_REQUIRED");
        assertError(send("POST", base(owner) + "/members", owner, Map.of("email", UUID.randomUUID() + "@example.com")), 404, "USER_NOT_FOUND");
        assertError(send("POST", base(owner) + "/members", owner, Map.of("email", " ")), 400, "VALIDATION_ERROR");
    }

    @Test
    void membershipIdCannotBeRemovedThroughAnotherWorkspace() throws Exception {
        Account owner = account();
        Account reader = account();
        MemberResponse member = share(owner, reader);
        assertError(send("DELETE", base(reader) + "/members/" + member.membershipId(), reader, null), 404, "MEMBERSHIP_NOT_FOUND");
        assertEquals(200, send("GET", base(owner), reader, null).statusCode());
    }

    @Test
    void validatesOptionalMetadataAndDoesNotSavePartialChanges() throws Exception {
        Account owner = account();
        SongResponse song = create(owner, Map.of("title", "Originalas", "originalKey", "C", "progression", "C G"));
        String path = base(owner) + "/songs/" + song.id();
        for (Map<String, Object> invalid : List.<Map<String, Object>>of(
                Map.of("title", " "), Map.of("title", "a".repeat(256)),
                Map.of("title", "X", "artist", "a".repeat(256)),
                Map.of("title", "X", "originalKey", "H"),
                Map.of("title", "X", "progression", "C H"),
                Map.of("title", "X", "progression", "C ".repeat(5001)),
                Map.of("title", "X", "bpm", 0), Map.of("title", "X", "bpm", -1))) {
            assertError(send("PUT", path, owner, invalid), 400, "VALIDATION_ERROR");
        }
        SongResponse unchanged = json.readValue(sendOk("GET", path, owner, null, 200), SongResponse.class);
        assertEquals(song, unchanged);
        assertError(send("POST", base(owner) + "/songs", owner, Map.of()), 400, "VALIDATION_ERROR");
    }

    @Test
    void acceptsLongChordSequencesAndIndependentKeyOrChords() throws Exception {
        Account owner = account();
        SongResponse longSong = create(owner, Map.of("title", "Ilgas", "progression", "C ".repeat(300)));
        assertNull(longSong.originalKey());
        assertTrue(longSong.progression().length() > 255);
        assertEquals(longSong, json.readValue(sendOk("GET", base(owner) + "/songs/" + longSong.id(), owner, null, 200), SongResponse.class));
        SongResponse onlyKey = create(owner, Map.of("title", "Tik tonacija", "originalKey", "Am"));
        assertEquals("Am", onlyKey.originalKey());
        assertNull(onlyKey.progression());
        SongResponse blanks = create(owner, Map.of("title", "Tušti laukai", "artist", " ", "originalKey", "", "progression", " "));
        assertNull(blanks.artist());
        assertNull(blanks.originalKey());
        assertNull(blanks.progression());
    }

    @Test
    void searchIsCaseInsensitiveLiteralAndLimitedToSelectedWorkspace() throws Exception {
        Account owner = account();
        Account other = account();
        create(owner, Map.of("title", "Ramus VAKARAS", "artist", "Kompozitorius"));
        create(owner, Map.of("title", "100% muzika"));
        create(other, Map.of("title", "VAKARAS svetimas"));
        assertEquals(1, tree(send("GET", base(owner) + "/songs?q=vakaras", owner, null), 200).size());
        assertEquals(1, tree(send("GET", base(owner) + "/songs?q=KOMPOZITORIUS", owner, null), 200).size());
        assertEquals(1, tree(send("GET", base(owner) + "/songs?q=%25", owner, null), 200).size());
        assertEquals(0, tree(send("GET", base(owner) + "/songs?q=nerasta", owner, null), 200).size());
        assertError(send("GET", base(owner) + "/songs?q=" + "a".repeat(256), owner, null), 400, "VALIDATION_ERROR");
    }

    @Test
    void transposingUsesSavedOriginalAndDoesNotMutateSong() throws Exception {
        Account owner = account();
        SongResponse song = create(owner, Map.of("title", "Originalas", "originalKey", "C", "progression", "C Am F G"));
        String path = base(owner) + "/songs/" + song.id();
        JsonNode result = tree(send("POST", path + "/transpose", owner, Map.of("endKey", "A")), 200);
        assertEquals(-3, result.get("semitones").asInt());
        assertEquals("A F#m D E", result.get("progression").asText());
        assertEquals("SHARPS", result.get("notation").asText());
        assertEquals(song, json.readValue(sendOk("GET", path, owner, null, 200), SongResponse.class));
        assertError(send("POST", path + "/transpose", owner, Map.of("endKey", "Am")), 400, "VALIDATION_ERROR");
        SongResponse empty = create(owner, Map.of("title", "Be akordų"));
        assertError(send("POST", base(owner) + "/songs/" + empty.id() + "/transpose", owner, Map.of("endKey", "D")), 409, "SONG_NOT_TRANSPOSABLE");
    }

    @Test
    void bothManualTranspositionFormsAreAvailableToReaders() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);
        JsonNode steps = tree(send("POST", base(owner) + "/transpose", reader, Map.of("progression", "C Am F G", "steps", 4)), 200);
        assertEquals("E C#m A B", steps.get("progression").asText());
        JsonNode keys = tree(send("POST", base(owner) + "/transpose-by-key", reader,
                Map.of("progression", "C Am F G", "startKey", "C", "endKey", "A")), 200);
        assertEquals("A F#m D E", keys.get("progression").asText());
        assertEquals(-3, keys.get("semitones").asInt());
        assertError(send("POST", base(owner) + "/transpose", reader, Map.of("progression", "H", "steps", 1)), 400, "VALIDATION_ERROR");
        assertError(send("POST", base(owner) + "/transpose", reader, Map.of("progression", "C")), 400, "VALIDATION_ERROR");
    }

    @Test
    void flatNotationAppliesToAllTranspositionPathsWithoutChangingOtherWorkspaceOrOriginal() throws Exception {
        Account owner = account();
        Account other = account();
        SongResponse original = create(owner, Map.of("title", "Originalas", "originalKey", "C", "progression", "C Am F G"));
        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.FLATS);

        JsonNode keys = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C", "endKey", "Db", "progression", "C Am F G")), 200);
        assertEquals("C", keys.get("startKey").asText());
        assertEquals("Db", keys.get("endKey").asText());
        assertEquals(1, keys.get("semitones").asInt());
        assertEquals("FLATS", keys.get("notation").asText());
        assertEquals("Db Bbm Gb Ab", keys.get("progression").asText());

        JsonNode steps = tree(send("POST", base(owner) + "/transpose", owner,
                Map.of("progression", "C Am F G", "steps", 1)), 200);
        assertTrue(steps.get("startKey").isNull());
        assertTrue(steps.get("endKey").isNull());
        assertEquals("FLATS", steps.get("notation").asText());
        assertEquals("Db Bbm Gb Ab", steps.get("progression").asText());

        String path = base(owner) + "/songs/" + original.id();
        assertEquals(keys, tree(send("POST", path + "/transpose", owner, Map.of("endKey", "Db")), 200));
        assertEquals(original, json.readValue(sendOk("GET", path, owner, null, 200), SongResponse.class));

        JsonNode unchanged = tree(send("POST", base(other) + "/transpose-by-key", other,
                Map.of("startKey", "C", "endKey", "Db", "progression", "C Am F G")), 200);
        assertEquals("SHARPS", unchanged.get("notation").asText());
        assertEquals("C#", unchanged.get("endKey").asText());
        assertEquals("C# A#m F# G#", unchanged.get("progression").asText());
    }

    @Test
    void readerUsesSharedWorkspaceNotationAndSeesChangesWithTheSameJwt() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);
        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.FLATS);

        Map<String, Object> request = Map.of("progression", "C Am F G", "steps", 1);
        JsonNode shared = tree(send("POST", base(owner) + "/transpose", reader, request), 200);
        assertEquals("FLATS", shared.get("notation").asText());
        assertEquals("Db Bbm Gb Ab", shared.get("progression").asText());
        JsonNode personal = tree(send("POST", base(reader) + "/transpose", reader, request), 200);
        assertEquals("SHARPS", personal.get("notation").asText());
        assertEquals("C# A#m F# G#", personal.get("progression").asText());

        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.SHARPS);
        JsonNode changed = tree(send("POST", base(owner) + "/transpose", reader, request), 200);
        assertEquals("SHARPS", changed.get("notation").asText());
        assertEquals("C# A#m F# G#", changed.get("progression").asText());
    }

    @Test
    void flatNotationFormatsEveryChromaticNoteAndPreservesMinorSuffixes() throws Exception {
        Account owner = account();
        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.FLATS);

        JsonNode result = tree(send("POST", base(owner) + "/transpose", owner, Map.of("steps", 0,
                "progression", "C C# D D# E F F# G G# A A# B Cm C#m Dm D#m Em Fm F#m Gm G#m Am A#m Bm")), 200);
        assertEquals("C Db D Eb E F Gb G Ab A Bb B Cm Dbm Dm Ebm Em Fm Gbm Gm Abm Am Bbm Bm",
                result.get("progression").asText());

        JsonNode sameKey = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C#", "endKey", "Db", "progression", "C# A#m")), 200);
        assertEquals(0, sameKey.get("semitones").asInt());
        assertEquals("Db", sameKey.get("startKey").asText());
        assertEquals("Db", sameKey.get("endKey").asText());
        assertEquals("Db Bbm", sameKey.get("progression").asText());
    }

    @Test
    void flatNotationPreservesShortestIntervalsAndMinorKeyTransposition() throws Exception {
        Account owner = account();
        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.FLATS);

        JsonNode down = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C", "endKey", "A", "progression", "C Am F G")), 200);
        assertEquals(-3, down.get("semitones").asInt());
        assertEquals("A Gbm D E", down.get("progression").asText());

        JsonNode six = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C", "endKey", "F#", "progression", "C Am F G")), 200);
        assertEquals(6, six.get("semitones").asInt());
        assertEquals("Gb", six.get("endKey").asText());
        assertEquals("Gb Ebm B Db", six.get("progression").asText());

        JsonNode minor = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "F#m", "endKey", "G#m", "progression", "F#m Bm C#")), 200);
        assertEquals("Gbm", minor.get("startKey").asText());
        assertEquals("Abm", minor.get("endKey").asText());
        assertEquals(2, minor.get("semitones").asInt());
        assertEquals("Abm Dbm Eb", minor.get("progression").asText());
    }

    @Test
    void requestCannotOverrideNotationStoredInTheWorkspace() throws Exception {
        Account owner = account();
        JsonNode result = tree(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C", "endKey", "Db", "progression", "C Am F G",
                        "notation", "FLATS", "outputNotation", "FLATS")), 200);

        assertEquals("SHARPS", result.get("notation").asText());
        assertEquals("C#", result.get("endKey").asText());
        assertEquals("C# A#m F# G#", result.get("progression").asText());
        assertEquals("SHARPS", tree(send("GET", base(owner), owner, null), 200).get("outputNotation").asText());
    }

    @Test
    void flatNotationDoesNotBypassInputValidationOrMissingSongData() throws Exception {
        Account owner = account();
        workspaceService.changeOutputNotation(owner.workspaceId(), owner.user().id(), OutputNotation.FLATS);
        assertError(send("POST", base(owner) + "/transpose", owner,
                Map.of("progression", "C H", "steps", 1)), 400, "VALIDATION_ERROR");
        assertError(send("POST", base(owner) + "/transpose-by-key", owner,
                Map.of("startKey", "C", "endKey", "Am", "progression", "C Am F G")), 400, "VALIDATION_ERROR");
        SongResponse empty = create(owner, Map.of("title", "Be transponavimo duomenų"));
        assertError(send("POST", base(owner) + "/songs/" + empty.id() + "/transpose", owner,
                Map.of("endKey", "Db")), 409, "SONG_NOT_TRANSPOSABLE");
    }

    @Test
    void ownerCanDeleteAndDeletedSongIsNoLongerReadable() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Šalinamas"));
        String path = base(owner) + "/songs/" + song.id();
        HttpResponse<String> deleted = send("DELETE", path, owner, null);
        assertEquals(204, deleted.statusCode());
        assertEquals("", deleted.body());
        assertError(send("GET", path, owner, null), 404, "SONG_NOT_FOUND");
        assertError(send("GET", path, reader, null), 404, "SONG_NOT_FOUND");
        assertEquals(0, tree(send("GET", base(owner) + "/songs", owner, null), 200).size());
    }

    @Test
    void oldDemoAndLibraryEndpointsAreRemoved() throws Exception {
        Account account = account();
        assertEquals(404, send("POST", "/api/demo/select-user", account, Map.of("profile", "A")).statusCode());
        assertEquals(404, send("GET", "/api/songs", account, null).statusCode());
        assertEquals(404, send("POST", "/api/transpose", account, Map.of("progression", "C", "steps", 1)).statusCode());
        assertEquals(404, send("POST", "/api/transpose-by-key", account, Map.of()).statusCode());
        assertFalse(users.findByEmail("demo-a@example.com").filter(user -> user.getPasswordHash() == null).isPresent());
        assertFalse(users.findByEmail("demo-b@example.com").filter(user -> user.getPasswordHash() == null).isPresent());
    }

    @Test
    void malformedJsonAndWrongContentTypeReturnSafeErrors() throws Exception {
        Account owner = account();
        for (String body : List.of("{", "null", "{\"title\":\"X\",\"bpm\":{}}",
                "{\"title\":\"X\",\"bpm\":1.5}", "{\"title\":\"X\",\"bpm\":2147483648}")) {
            HttpRequest request = HttpRequest.newBuilder(uri(base(owner) + "/songs"))
                    .header("Authorization", "Bearer " + owner.token()).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(400, response.statusCode());
            assertFalse(response.body().contains("trace"));
            assertFalse(response.body().contains("org.hibernate"));
        }
        HttpRequest plain = HttpRequest.newBuilder(uri(base(owner) + "/songs"))
                .header("Authorization", "Bearer " + owner.token()).header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("title=X")).build();
        assertError(client.send(plain, HttpResponse.BodyHandlers.ofString()), 415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(send("GET", "/api/workspaces/ne-skaicius/songs", owner, null), 400, "INVALID_REQUEST");
        assertError(send("POST", base(owner) + "/transpose", owner,
                Map.of("progression", "C G", "steps", 1.5)), 400, "INVALID_REQUEST");
    }

    @Test
    void preferredTranspositionChoosesNearestCompatibleKeyAndLeavesOriginalUnchanged() throws Exception {
        Account owner = account();
        record Example(String start, String progression, List<String> keys, String end, int steps, String result) { }
        List<Example> examples = List.of(
                new Example("C", "C Am F G", List.of("D", "G"), "D", 2, "D Bm G A"),
                new Example("C", "C Am F G", List.of("A", "E"), "A", -3, "A F#m D E"),
                new Example("C", "C Am F G", List.of("C", "G"), "C", 0, "C Am F G"),
                new Example("C", "C Am F G", List.of("B", "C#"), "C#", 1, "C# A#m F# G#"),
                new Example("C", "C Am F G", List.of("F#"), "F#", 6, "F# D#m B C#"),
                new Example("C", "C Am F G", List.of("Db", "C#"), "C#", 1, "C# A#m F# G#"),
                new Example("C#", "C# A#m F# G#", List.of("Db", "F"), "C#", 0, "C# A#m F# G#"),
                new Example("Am", "Am Dm E Am", List.of("Cm", "Gm", "A"), "Gm", -2, "Gm Cm D Gm"),
                new Example("Am", "Am Dm E Am", List.of("G#m", "Bbm"), "A#m", 1, "A#m D#m F A#m"));

        for (Example example : examples) {
            SongResponse original = create(owner, Map.of("title", "Parinkimas", "originalKey", example.start(), "progression", example.progression()));
            JsonNode settings = tree(send("PATCH", base(owner), owner, Map.of("preferredKeys", example.keys())), 200);
            JsonNode result = tree(send("POST", base(owner) + "/songs/" + original.id() + "/transpose-preferred", owner, null), 200);
            assertEquals(example.start(), result.get("startKey").asText());
            assertEquals(example.end(), result.get("endKey").asText());
            assertEquals(example.steps(), result.get("semitones").asInt());
            assertEquals(example.result(), result.get("progression").asText());
            assertEquals("SHARPS", result.get("notation").asText());
            assertEquals(original, json.readValue(sendOk("GET", base(owner) + "/songs/" + original.id(), owner, null, 200), SongResponse.class));
            assertEquals(settings, tree(send("GET", base(owner), owner, null), 200));
        }
    }

    @Test
    void preferredTranspositionRejectsEmptyOrWrongModePreferences() throws Exception {
        Account owner = account();
        SongResponse major = create(owner, Map.of("title", "Mažoras", "originalKey", "C", "progression", "C Am F G"));
        SongResponse minor = create(owner, Map.of("title", "Minoras", "originalKey", "Am", "progression", "Am Dm E Am"));
        for (List<String> keys : List.<List<String>>of(List.of(), List.of("Am", "Dm"))) {
            sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", keys), 200);
            assertError(send("POST", base(owner) + "/songs/" + major.id() + "/transpose-preferred", owner, null), 409, "NO_PREFERRED_KEY");
        }
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("C", "D")), 200);
        assertError(send("POST", base(owner) + "/songs/" + minor.id() + "/transpose-preferred", owner, null), 409, "NO_PREFERRED_KEY");
    }

    @Test
    void preferredTranspositionNeedsBothOriginalKeyAndTextChords() throws Exception {
        Account owner = account();
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("D")), 200);
        for (Map<String, Object> metadata : List.<Map<String, Object>>of(Map.of("title", "Vien pavadinimas"),
                Map.of("title", "Tik tonacija", "originalKey", "C"), Map.of("title", "Tik akordai", "progression", "C Am F G"))) {
            SongResponse song = create(owner, metadata);
            assertError(send("POST", base(owner) + "/songs/" + song.id() + "/transpose-preferred", owner, null), 409, "SONG_NOT_TRANSPOSABLE");
        }
    }

    @Test
    void sharedSongUsesReadersOwnKeysAndSongWorkspacesNotationWithSameJwt() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Bendrinamas", "originalKey", "C", "progression", "C Am F G"));
        sendOk("PATCH", base(owner), owner, Map.of("outputNotation", "FLATS", "preferredKeys", List.of("G")), 200);
        sendOk("PATCH", base(reader), reader, Map.of("outputNotation", "SHARPS", "preferredKeys", List.of("Db")), 200);
        String path = base(owner) + "/songs/" + song.id() + "/transpose-preferred";

        JsonNode result = tree(send("POST", path, reader,
                Map.of("userId", owner.user().id(), "endKey", "G", "preferredKeys", List.of("G"), "outputNotation", "SHARPS", "progression", "H")), 200);
        assertEquals("Db", result.get("endKey").asText());
        assertEquals(1, result.get("semitones").asInt());
        assertEquals("FLATS", result.get("notation").asText());
        assertEquals("Db Bbm Gb Ab", result.get("progression").asText());

        JsonNode ownersResult = tree(send("POST", path, owner, null), 200);
        assertEquals("G", ownersResult.get("endKey").asText());
        assertEquals(-5, ownersResult.get("semitones").asInt());

        sendOk("PATCH", base(reader), reader, Map.of("preferredKeys", List.of("A")), 200);
        assertEquals("A", tree(send("POST", path, reader, null), 200).get("endKey").asText());
        sendOk("PATCH", base(owner), owner, Map.of("outputNotation", "SHARPS"), 200);
        sendOk("PATCH", base(reader), reader, Map.of("preferredKeys", List.of("Db")), 200);
        assertEquals("C# A#m F# G#", tree(send("POST", path, reader, null), 200).get("progression").asText());
        assertEquals(song, json.readValue(sendOk("GET", base(owner) + "/songs/" + song.id(), owner, null, 200), SongResponse.class));
    }

    @Test
    void sharedSongCannotUseOwnersKeysWhenReaderHasNone() throws Exception {
        Account owner = account();
        Account reader = account();
        share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Bendrinamas", "originalKey", "C", "progression", "C Am F G"));
        sendOk("PATCH", base(owner), owner, Map.of("preferredKeys", List.of("D")), 200);
        assertError(send("POST", base(owner) + "/songs/" + song.id() + "/transpose-preferred", reader, null), 409, "NO_PREFERRED_KEY");
    }

    @Test
    void preferredTranspositionChecksWorkspaceSongAndRevokedMembership() throws Exception {
        Account owner = account();
        Account reader = account();
        Account stranger = account();
        MemberResponse member = share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Saugomas", "originalKey", "C", "progression", "C Am F G"));
        sendOk("PATCH", base(reader), reader, Map.of("preferredKeys", List.of("D")), 200);
        String path = base(owner) + "/songs/" + song.id() + "/transpose-preferred";
        assertError(send("POST", path + "?userId=" + owner.user().id(), stranger, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("POST", base(reader) + "/songs/" + song.id() + "/transpose-preferred", reader, null), 404, "SONG_NOT_FOUND");
        assertError(send("POST", base(owner) + "/songs/" + Long.MAX_VALUE + "/transpose-preferred", reader, null), 404, "SONG_NOT_FOUND");
        assertError(send("POST", "/api/workspaces/" + Long.MAX_VALUE + "/songs/" + song.id() + "/transpose-preferred", reader, null), 404, "WORKSPACE_NOT_FOUND");
        assertEquals("D", tree(send("POST", path, reader, null), 200).get("endKey").asText());
        sendOk("DELETE", base(owner) + "/members/" + member.membershipId(), owner, null, 204);
        assertError(send("POST", path, reader, null), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    void progressStartsAbsentAndEachStatusPersistsWithServerTimestamp() throws Exception {
        Account owner = account();
        SongResponse song = create(owner, Map.of("title", "Pažangos kūrinys"));
        String path = base(owner) + "/songs/" + song.id();
        assertNull(song.learningStatus()); assertNull(song.progressUpdatedAt());
        assertTrue(tree(send("GET", path, owner, null), 200).get("learningStatus").isNull());
        assertTrue(tree(send("GET", base(owner) + "/songs", owner, null), 200).get(0).get("progressUpdatedAt").isNull());
        assertEquals(0, progress.countBySong_Id(song.id()));
        for (String status : List.of("PLANNED", "LEARNING", "LEARNED")) {
            var before = java.time.Instant.now().minusSeconds(1);
            JsonNode updated = tree(send("PUT", path + "/progress", owner,
                    Map.of("status", status, "updatedAt", "2000-01-01T00:00:00Z")), 200);
            assertEquals(status, updated.get("learningStatus").asText());
            var time = java.time.Instant.parse(updated.get("progressUpdatedAt").asText());
            assertTrue(time.isAfter(before) && time.isBefore(java.time.Instant.now().plusSeconds(1)));
            assertEquals(updated, tree(send("GET", path, owner, null), 200));
            assertEquals(updated, tree(send("GET", base(owner) + "/songs?q=pažangos", owner, null), 200).get(0));
            assertEquals(1, progress.countBySong_Id(song.id()));
        }
    }

    @Test
    void ownerAndReaderSeeOnlyTheirOwnProgressIncludingListsAndSearch() throws Exception {
        Account owner = account(); Account reader = account(); share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Bendras kūrinys"));
        String path = base(owner) + "/songs/" + song.id();
        sendOk("PUT", path + "/progress", owner, Map.of("status", "PLANNED"), 200);
        assertTrue(tree(send("GET", path, reader, null), 200).get("learningStatus").isNull());
        sendOk("PUT", path + "/progress?userId=" + owner.user().id(), reader,
                Map.of("status", "LEARNED", "userId", owner.user().id()), 200);
        for (String suffix : List.of("", "?q=bendras")) {
            assertEquals("PLANNED", tree(send("GET", base(owner) + "/songs" + suffix, owner, null), 200).get(0).get("learningStatus").asText());
            assertEquals("LEARNED", tree(send("GET", base(owner) + "/songs" + suffix, reader, null), 200).get(0).get("learningStatus").asText());
        }
        assertEquals(2, progress.countBySong_Id(song.id()));
    }

    @Test
    void clearingProgressIsIdempotentAndDoesNotClearAnotherUsersState() throws Exception {
        Account owner = account(); Account reader = account(); share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Valymas"));
        String path = base(owner) + "/songs/" + song.id();
        sendOk("PUT", path + "/progress", owner, Map.of("status", "LEARNING"), 200);
        sendOk("PUT", path + "/progress", reader, Map.of("status", "LEARNED"), 200);
        sendOk("DELETE", path + "/progress?userId=" + owner.user().id(), reader, null, 204);
        sendOk("DELETE", path + "/progress", reader, null, 204);
        JsonNode cleared = tree(send("GET", path, reader, null), 200);
        assertTrue(cleared.get("learningStatus").isNull()); assertTrue(cleared.get("progressUpdatedAt").isNull());
        assertEquals("LEARNING", tree(send("GET", path, owner, null), 200).get("learningStatus").asText());
        assertEquals(1, progress.countBySong_Id(song.id()));
    }

    @Test
    void progressRequiresCurrentMembershipAndReturnsAfterAccessIsRestored() throws Exception {
        Account owner = account(); Account reader = account(); Account stranger = account();
        MemberResponse member = share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Prieiga"));
        String path = base(owner) + "/songs/" + song.id();
        assertError(send("PUT", path + "/progress", stranger, Map.of("status", "LEARNING")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("DELETE", path + "/progress", stranger, null), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("PUT", base(reader) + "/songs/" + song.id() + "/progress", reader, Map.of("status", "LEARNING")), 404, "SONG_NOT_FOUND");
        assertError(send("PUT", base(owner) + "/songs/" + Long.MAX_VALUE + "/progress", reader, Map.of("status", "LEARNING")), 404, "SONG_NOT_FOUND");
        sendOk("PUT", path + "/progress", reader, Map.of("status", "LEARNING"), 200);
        sendOk("DELETE", base(owner) + "/members/" + member.membershipId(), owner, null, 204);
        assertError(send("PUT", path + "/progress", reader, Map.of("status", "LEARNED")), 404, "WORKSPACE_NOT_FOUND");
        assertError(send("DELETE", path + "/progress", reader, null), 404, "WORKSPACE_NOT_FOUND");
        share(owner, reader);
        assertEquals("LEARNING", tree(send("GET", path, reader, null), 200).get("learningStatus").asText());
    }

    @Test
    void invalidProgressDoesNotChangeTheSavedState() throws Exception {
        Account owner = account(); SongResponse song = create(owner, Map.of("title", "Validavimas"));
        String path = base(owner) + "/songs/" + song.id();
        sendOk("PUT", path + "/progress", owner, Map.of("status", "LEARNING"), 200);
        JsonNode before = tree(send("GET", path, owner, null), 200);
        for (Object invalid : List.of("UNKNOWN", "learning", "", 0, 1, true, Map.of(), List.of("LEARNING"))) {
            assertEquals(400, send("PUT", path + "/progress", owner, Map.of("status", invalid)).statusCode());
            assertEquals(before, tree(send("GET", path, owner, null), 200));
        }
        for (Map<String, Object> invalid : List.<Map<String, Object>>of(Map.of(), Collections.singletonMap("status", null))) {
            assertError(send("PUT", path + "/progress", owner, invalid), 400, "VALIDATION_ERROR");
        }
        assertEquals(before, tree(send("GET", path, owner, null), 200));
    }

    @Test
    void metadataEditingCannotOverwriteProgressAndReturnsCurrentPersonalFields() throws Exception {
        Account owner = account(); SongResponse song = create(owner, Map.of("title", "Originalas"));
        String path = base(owner) + "/songs/" + song.id();
        JsonNode state = tree(send("PUT", path + "/progress", owner, Map.of("status", "LEARNING")), 200);
        JsonNode edited = tree(send("PUT", path, owner,
                Map.of("title", "Pakeistas", "learningStatus", "LEARNED", "progressUpdatedAt", "2000-01-01T00:00:00Z")), 200);
        assertEquals("Pakeistas", edited.get("title").asText());
        assertEquals(state.get("learningStatus"), edited.get("learningStatus"));
        assertEquals(state.get("progressUpdatedAt"), edited.get("progressUpdatedAt"));
    }

    @Test
    void deletingSongCascadesAllUsersProgress() throws Exception {
        Account owner = account(); Account reader = account(); share(owner, reader);
        SongResponse song = create(owner, Map.of("title", "Šalinamas su pažanga"));
        String path = base(owner) + "/songs/" + song.id();
        sendOk("PUT", path + "/progress", owner, Map.of("status", "PLANNED"), 200);
        sendOk("PUT", path + "/progress", reader, Map.of("status", "LEARNED"), 200);
        assertEquals(2, progress.countBySong_Id(song.id()));
        sendOk("DELETE", path, owner, null, 204);
        assertEquals(0, progress.countBySong_Id(song.id()));
        assertError(send("DELETE", path + "/progress", reader, null), 404, "SONG_NOT_FOUND");
    }

    @Test
    void simultaneousProgressUpdatesCreateOnlyOnePersonalRecord() throws Exception {
        Account owner = account(); SongResponse song = create(owner, Map.of("title", "Vienalaikis įrašymas"));
        String path = base(owner) + "/songs/" + song.id();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> { start.await(); return send("PUT", path + "/progress", owner, Map.of("status", "PLANNED")); });
            var second = executor.submit(() -> { start.await(); return send("PUT", path + "/progress", owner, Map.of("status", "LEARNING")); });
            start.countDown();
            assertEquals(200, first.get(20, java.util.concurrent.TimeUnit.SECONDS).statusCode());
            assertEquals(200, second.get(20, java.util.concurrent.TimeUnit.SECONDS).statusCode());
        }
        assertEquals(1, progress.countBySong_Id(song.id()));
        assertTrue(List.of("PLANNED", "LEARNING").contains(tree(send("GET", path, owner, null), 200).get("learningStatus").asText()));
    }

    private Account account() throws Exception {
        String email = "workspace-api-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        UserResponse user = json.readValue(sendOk("POST", "/api/auth/register", null,
                Map.of("name", "Bibliotekos testas", "email", email, "password", PASSWORD), 201), UserResponse.class);
        LoginResponse login = json.readValue(sendOk("POST", "/api/auth/login", null,
                Map.of("email", email, "password", PASSWORD), 200), AuthController.LoginResponse.class);
        Account partial = new Account(user, login.accessToken(), null);
        Long workspaceId = tree(send("GET", "/api/workspaces", partial, null), 200).get(0).get("id").asLong();
        return new Account(user, login.accessToken(), workspaceId);
    }

    private MemberResponse share(Account owner, Account reader) throws Exception {
        return json.readValue(sendOk("POST", base(owner) + "/members", owner,
                Map.of("email", reader.user().email()), 201), MemberResponse.class);
    }

    private SongResponse create(Account owner, Map<String, ?> body) throws Exception {
        return json.readValue(sendOk("POST", base(owner) + "/songs", owner, body, 201), SongResponse.class);
    }

    private String base(Account account) { return "/api/workspaces/" + account.workspaceId(); }
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private HttpResponse<String> send(String method, String path, Account account, Object body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (account != null) request.header("Authorization", "Bearer " + account.token());
        if (body != null) request.header("Content-Type", "application/json");
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String sendOk(String method, String path, Account account, Object body, int expected) throws Exception {
        HttpResponse<String> response = send(method, path, account, body);
        assertEquals(expected, response.statusCode(), response.body());
        return response.body();
    }

    private JsonNode tree(HttpResponse<String> response, int status) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").contains("application/json"));
        return json.readTree(response.body());
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        JsonNode data = tree(response, status);
        assertEquals(2, data.size(), response.body());
        assertEquals(code, json.readValue(response.body(), ApiError.class).code());
        assertFalse(response.body().contains(PASSWORD));
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
    }

    private record Account(UserResponse user, String token, Long workspaceId) {
        @Override public String toString() { return "Account[" + user.id() + "]"; }
    }
}
