package org.example.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    // Pastovus raktas naudojamas tik unit testuose, ne programos konfigūracijoje.
    private static final String TEST_SECRET = secret(32, (byte) 1);

    private final JwtConfiguration configuration = new JwtConfiguration();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final SecretKey key = configuration.jwtSigningKey(TEST_SECRET);
    private final JwtEncoder encoder = configuration.jwtEncoder(key);
    private final JwtService service = service(TEST_SECRET, clock);

    @Test
    void tokenContainsUserIdAndExpiresInThirtyMinutesWithoutPrivateAccountData() {
        Jwt token = service.createToken(42L);

        assertEquals(42L, service.validateAndGetUserId(token.getTokenValue()));
        assertEquals(MacAlgorithm.HS256, token.getHeaders().get("alg"));
        assertEquals("42", token.getSubject());
        assertEquals(JwtService.ISSUER, token.getClaimAsString(JwtClaimNames.ISS));
        assertEquals(List.of(JwtService.AUDIENCE), token.getAudience());
        assertEquals(NOW, token.getIssuedAt());
        assertEquals(NOW.plusSeconds(1800), token.getExpiresAt());
        assertFalse(token.hasClaim("password"));
        assertFalse(token.hasClaim("passwordHash"));
        assertFalse(token.hasClaim("email"));
        assertFalse(token.hasClaim("role"));
        assertFalse(token.hasClaim("workspaceId"));
    }

    @Test
    void recreatedServiceValidatesExistingTokenWithTheSameKey() {
        String token = service.createToken(42L).getTokenValue();
        JwtService recreated = service(TEST_SECRET, clock);

        assertEquals(42L, recreated.validateAndGetUserId(token));
    }

    @Test
    void changedPayloadWithoutANewSignatureIsRejected() {
        String[] original = service.createToken(42L).getTokenValue().split("\\.");
        String[] changed = service.createToken(43L).getTokenValue().split("\\.");
        String tampered = original[0] + "." + changed[1] + "." + original[2];

        assertRejected(service, tampered);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String token = service.createToken(42L).getTokenValue();
        JwtService anotherKey = service(secret(32, (byte) 2), clock);

        assertRejected(anotherKey, token);
    }

    @Test
    void tokenIsValidBeforeExpiryAndRejectedAtTheExpiryBoundary() {
        String token = service.createToken(42L).getTokenValue();
        JwtService beforeExpiry = service(TEST_SECRET, Clock.fixed(NOW.plusSeconds(1799), ZoneOffset.UTC));
        JwtService atExpiry = service(TEST_SECRET, Clock.fixed(NOW.plusSeconds(1800), ZoneOffset.UTC));

        assertEquals(42L, beforeExpiry.validateAndGetUserId(token));
        assertRejected(atExpiry, token);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        assertRejected(service, signedToken(claims -> claims.issuer("kita-sistema")));
    }

    @Test
    void tokenForAnotherAudienceIsRejected() {
        assertRejected(service, signedToken(claims -> claims.audience(List.of("kitas-api"))));
    }

    @Test
    void missingOrInvalidUserIdIsRejected() {
        assertRejected(service, signedToken(claims -> claims.claims(values -> values.remove(JwtClaimNames.SUB))));
        for (String invalidId : List.of("abc", "0", "-1", "9223372036854775808")) {
            assertRejected(service, signedToken(claims -> claims.subject(invalidId)));
        }
    }

    @Test
    void missingIssueOrExpiryTimeIsRejected() {
        for (String claim : List.of(JwtClaimNames.IAT, JwtClaimNames.EXP)) {
            assertRejected(service, signedToken(claims -> claims.claims(values -> values.remove(claim))));
        }
    }

    @Test
    void futureIssueTimeOrNotBeforeTimeIsRejected() {
        assertRejected(service, signedToken(claims -> claims.issuedAt(NOW.plusSeconds(60))));
        assertRejected(service, signedToken(claims -> claims.notBefore(NOW.plusSeconds(60))));
    }

    @Test
    void unsignedTokenAndAnUnapprovedAlgorithmAreRejected() {
        String[] valid = service.createToken(42L).getTokenValue().split("\\.");
        String unsignedHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        assertRejected(service, unsignedHeader + "." + valid[1] + ".");

        SecretKey longKey = configuration.jwtSigningKey(secret(64, (byte) 3));
        JwtEncoder hs512Encoder = NimbusJwtEncoder.withSecretKey(longKey).algorithm(MacAlgorithm.HS512).build();
        String hs512Token = hs512Encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS512).type("JWT").build(), validClaims().build())).getTokenValue();
        JwtService hs256Only = new JwtService(configuration.jwtEncoder(longKey),
                configuration.jwtDecoder(longKey, clock), clock);

        assertRejected(hs256Only, hs512Token);
    }

    @Test
    void missingBlankOrMalformedTokenIsRejected() {
        for (String token : Arrays.asList(null, "", "   ", "ne-zetonas", "a.b.c")) {
            assertRejected(service, token);
        }
    }

    @Test
    void missingOrNonPositiveUserIdCannotBeUsedToIssueToken() {
        for (Long userId : Arrays.asList(null, 0L, -1L)) {
            assertThrows(IllegalArgumentException.class, () -> service.createToken(userId));
        }
    }

    @Test
    void missingMalformedOrShortSigningKeyIsRejected() {
        for (String invalidKey : Arrays.asList(null, "", "   ", "ne-base64!", secret(31, (byte) 1))) {
            assertThrows(IllegalArgumentException.class, () -> configuration.jwtSigningKey(invalidKey));
        }
    }

    private JwtService service(String secret, Clock validationClock) {
        SecretKey signingKey = configuration.jwtSigningKey(secret);
        return new JwtService(configuration.jwtEncoder(signingKey),
                configuration.jwtDecoder(signingKey, validationClock), validationClock);
    }

    private String signedToken(Consumer<JwtClaimsSet.Builder> changes) {
        JwtClaimsSet.Builder claims = validClaims();
        changes.accept(claims);
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims.build())).getTokenValue();
    }

    private JwtClaimsSet.Builder validClaims() {
        return JwtClaimsSet.builder().issuer(JwtService.ISSUER).audience(List.of(JwtService.AUDIENCE))
                .subject("42").issuedAt(NOW).expiresAt(NOW.plusSeconds(1800));
    }

    private void assertRejected(JwtService validator, String token) {
        assertThrows(JwtException.class, () -> validator.validateAndGetUserId(token));
    }

    private static String secret(int length, byte value) {
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, value);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
