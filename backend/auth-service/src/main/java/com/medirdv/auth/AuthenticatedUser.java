package com.medirdv.auth;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
class AuthenticatedUser {
    private final String secret;
    AuthenticatedUser(@Value("${auth.jwt-secret}") String secret) { this.secret = secret; }

    UUID fromHeader(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new MfaUnauthorizedException();
        try {
            var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("medirdv-auth"));
            var jwt = decoder.decode(authorization.substring(7));
            if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) throw new MfaUnauthorizedException();
            return UUID.fromString(jwt.getSubject());
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) { throw new MfaUnauthorizedException(); }
    }
}
