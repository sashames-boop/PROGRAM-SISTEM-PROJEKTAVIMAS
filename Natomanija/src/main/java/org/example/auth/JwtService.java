package org.example.auth;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class JwtService {

    public static final String ISSUER = "natomanija";
    public static final String AUDIENCE = "natomanija-api";
    public static final Duration TOKEN_LIFETIME = Duration.ofMinutes(30);

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, JwtDecoder decoder, Clock clock) {
        this.encoder = encoder;
        this.decoder = decoder;
        this.clock = clock;
    }

    public Jwt createToken(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Tokenui reikia teigiamo naudotojo ID.");
        }

        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(TOKEN_LIFETIME))
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims));
    }

    public Long validateAndGetUserId(String token) {
        if (token == null || token.isBlank()) {
            throw new BadJwtException("Nepateiktas prieigos tokenas.");
        }
        return Long.valueOf(decoder.decode(token).getSubject());
    }
}
