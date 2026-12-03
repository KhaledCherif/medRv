package com.medirdv.auth.workflow;

import com.medirdv.auth.error.MfaUnauthorizedException;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.time.Instant;
import java.sql.Timestamp;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;

@Component
public class AuthenticatedUser {
    private final String secret;
    private final JdbcTemplate jdbc;
    AuthenticatedUser(@Value("${auth.jwt-secret}") String secret, JdbcTemplate jdbc) { this.secret = secret; this.jdbc = jdbc; }

    public UUID fromHeader(String authorization) {
        return sessionFromHeader(authorization).userId();
    }

    public Session sessionFromHeader(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new MfaUnauthorizedException();
        try {
            var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("medirdv-auth"));
            var jwt = decoder.decode(authorization.substring(7));
            if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) throw new MfaUnauthorizedException();
            UUID userId = UUID.fromString(jwt.getSubject());
            UUID sessionId = UUID.fromString(jwt.getId());
            Integer valid = jdbc.queryForObject("SELECT COUNT(*) FROM access_sessions s JOIN auth_users u ON u.user_id = s.user_id WHERE s.session_id = ? AND s.user_id = ? AND s.revoked_at IS NULL AND s.expires_at > ? AND u.email_verified = true", Integer.class, sessionId, userId, Timestamp.from(Instant.now()));
            if (valid == null || valid != 1) throw new MfaUnauthorizedException();
            return new Session(userId, sessionId);
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) { throw new MfaUnauthorizedException(); }
    }
    public record Session(UUID userId, UUID sessionId) { }
}
