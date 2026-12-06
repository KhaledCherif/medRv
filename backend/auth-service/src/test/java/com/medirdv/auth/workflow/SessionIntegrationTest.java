package com.medirdv.auth.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@SpringBootTest
@AutoConfigureMockMvc
class SessionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccessTokenIssuer issuer;
    UUID userId;
    String first;
    UUID firstSession;

    @BeforeEach void prepare() {
        cleanup();
        userId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, 'PATIENT', true, ?)", userId, "user@example.test", Timestamp.from(Instant.now()));
        first = "Bearer " + issuer.issue(userId, "PATIENT").accessToken();
        firstSession = jdbc.queryForObject("SELECT session_id FROM access_sessions WHERE user_id = ?", UUID.class, userId);
    }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM mfa_challenges");
        jdbc.update("DELETE FROM totp_configurations");
        jdbc.update("DELETE FROM magic_link_tokens");
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
    }

    @Test void currentUserReadsAccountAndLogoutRevokesOnlyCurrentSession() throws Exception {
        String second = "Bearer " + issuer.issue(userId, "PATIENT").accessToken();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.userId").value(userId.toString())).andExpect(jsonPath("$.email").value("user@example.test"))
                .andExpect(jsonPath("$.roles[0]").value("PATIENT")).andExpect(jsonPath("$.emailVerified").value(true));
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", first)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/mfa/status").header("Authorization", first)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", second)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT revoked_at FROM access_sessions WHERE session_id = ?", Timestamp.class, firstSession)).isNotNull();
    }

    @Test void rejectsMissingInvalidExpiredOrUntrackedSessions() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        jdbc.update("UPDATE access_sessions SET expires_at = ? WHERE session_id = ?", Timestamp.from(Instant.now().minusSeconds(1)), firstSession);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        jdbc.update("DELETE FROM access_sessions WHERE session_id = ?", firstSession);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isUnauthorized());
    }

    @Test void rejectsUnverifiedAccountAndReturnsLatestRole() throws Exception {
        jdbc.update("UPDATE auth_users SET role = 'DOCTOR' WHERE user_id = ?", userId);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("DOCTOR"));
        jdbc.update("UPDATE auth_users SET email_verified = false WHERE user_id = ?", userId);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", first)).andExpect(status().isUnauthorized());
    }

    @Test void rejectsExpiredJwtEvenWhenSessionRowIsStillActive() throws Exception {
        UUID session = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO access_sessions (session_id, user_id, expires_at) VALUES (?, ?, ?)", session, userId, Timestamp.from(now.plusSeconds(60)));
        var claims = JwtClaimsSet.builder().issuer("medirdv-auth").subject(userId.toString()).id(session.toString())
                .issuedAt(now.minusSeconds(120)).expiresAt(now.minusSeconds(1)).build();
        var key = new SecretKeySpec("test-only-secret-with-more-than-32-bytes-123456".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        String token = new NimbusJwtEncoder(new ImmutableSecret<>(key)).encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }
}
