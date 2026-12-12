package org.example.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class JwtConfiguration {

    @Bean
    public Clock jwtClock() {
        return Clock.systemUTC();
    }

    @Bean
    public SecretKey jwtSigningKey(@Value("${natomanija.jwt.secret}") String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalArgumentException("Nustatykite JWT_SECRET aplinkos kintamąjį.");
        }

        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Secret.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("JWT_SECRET turi būti Base64 koduotas raktas.");
        }
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET raktą turi sudaryti bent 32 baitai.");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSigningKey).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSigningKey, Clock jwtClock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(jwtClock);

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps,
                new JwtIssuerValidator(JwtService.ISSUER),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        audience -> audience != null && audience.contains(JwtService.AUDIENCE)),
                new JwtClaimValidator<String>(JwtClaimNames.SUB, this::isPositiveUserId),
                new JwtClaimValidator<Instant>(JwtClaimNames.IAT,
                        issuedAt -> issuedAt != null && !issuedAt.isAfter(jwtClock.instant())),
                // Galiojimas baigiasi tiksliai exp momentu; exp laukas privalomas.
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP,
                        expiresAt -> expiresAt != null && jwtClock.instant().isBefore(expiresAt))
        ));
        return decoder;
    }

    private boolean isPositiveUserId(String subject) {
        try {
            return subject != null && Long.parseLong(subject) > 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}
