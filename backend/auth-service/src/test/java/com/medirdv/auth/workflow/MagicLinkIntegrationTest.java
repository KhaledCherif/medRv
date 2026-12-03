package com.medirdv.auth.workflow;

import com.medirdv.auth.mail.VerificationMailer;
import com.medirdv.auth.error.InvalidMagicLinkException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MagicLinkIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired MagicLinkService service;
    @MockBean VerificationMailer mailer;
    private UUID userId;

    @BeforeEach void prepare() {
        cleanup(); reset(mailer); userId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, 'DOCTOR', true, ?)", userId, "user@example.test", Timestamp.from(Instant.now()));
    }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM magic_link_tokens");
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
    }
    private org.springframework.test.web.servlet.ResultActions request(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/magic-link").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"));
    }
    private org.springframework.test.web.servlet.ResultActions consume(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/magic-link/consume").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"));
    }

    @Test void sendsHashedTokenAndIssuesSignedSingleUseJwt() throws Exception {
        request("USER@example.test").andExpect(status().isAccepted());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendMagicLink(eq("user@example.test"), token.capture());
        assertThat(jdbc.queryForObject("SELECT token_hash FROM magic_link_tokens", String.class)).isEqualTo(RegistrationService.hash(token.getValue()));
        String response = consume(token.getValue()).andExpect(status().isOk()).andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.userId").value(userId.toString())).andExpect(jsonPath("$.roles[0]").value("DOCTOR"))
                .andReturn().getResponse().getContentAsString();
        String jwt = mapper.readTree(response).get("accessToken").asText();
        var key = new SecretKeySpec("test-only-secret-with-more-than-32-bytes-123456".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var decoded = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().decode(jwt);
        assertThat(decoded.getSubject()).isEqualTo(userId.toString());
        assertThat(decoded.getClaimAsStringList("roles")).containsExactly("DOCTOR");
        assertThat(decoded.getExpiresAt()).isAfter(Instant.now());
        consume(token.getValue()).andExpect(status().isBadRequest());
    }

    @Test void rejectsUnknownAndDoesNotSendToUnverifiedAccount() throws Exception {
        request("missing@example.test").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        jdbc.update("UPDATE auth_users SET email_verified = false WHERE user_id = ?", userId);
        request("user@example.test").andExpect(status().isAccepted());
        verifyNoInteractions(mailer);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM magic_link_tokens", Integer.class)).isZero();
    }

    @Test void expiredAndUnknownLinksAreRejectedAndFailedDeliveryRollsBack() throws Exception {
        String token = "expired-token";
        jdbc.update("INSERT INTO magic_link_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), userId, RegistrationService.hash(token), Timestamp.from(Instant.now().minusSeconds(1)), Timestamp.from(Instant.now().minusSeconds(60)));
        consume(token).andExpect(status().isBadRequest());
        consume("missing").andExpect(status().isBadRequest());
        doThrow(new IllegalStateException("synthetic failure")).when(mailer).sendMagicLink(anyString(), anyString());
        request("user@example.test").andExpect(status().isInternalServerError());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM magic_link_tokens", Integer.class)).isEqualTo(1);
    }

    @Test void onlyOneConcurrentConsumeSucceeds() throws Exception {
        String token = "concurrent-token";
        jdbc.update("INSERT INTO magic_link_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), userId, RegistrationService.hash(token), Timestamp.from(Instant.now().plusSeconds(60)), Timestamp.from(Instant.now()));
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task = () -> { start.await(); try { service.consume(token); return true; } catch (InvalidMagicLinkException ex) { return false; } };
            var first = executor.submit(task); var second = executor.submit(task); start.countDown();
            assertThat((first.get() ? 1 : 0) + (second.get() ? 1 : 0)).isEqualTo(1);
        } finally { executor.shutdownNow(); }
    }

    @Test void unknownAccountProbingIsRateLimited() throws Exception {
        for (int i = 0; i < 11; i++) {
            var call = mvc.perform(post("/api/v1/auth/magic-link").with(req -> { req.setRemoteAddr("192.0.2.50"); return req; })
                    .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"missing@example.test\"}"));
            if (i < 10) call.andExpect(status().isNotFound()); else call.andExpect(status().isTooManyRequests());
        }
    }
}
