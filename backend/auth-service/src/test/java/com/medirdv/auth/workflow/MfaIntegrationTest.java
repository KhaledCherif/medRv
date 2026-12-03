package com.medirdv.auth.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MfaIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired AccessTokenIssuer issuer;
    UUID userId;
    String bearer;

    @BeforeEach void prepare() {
        cleanup();
        userId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, 'PATIENT', true, ?)", userId, "mfa@example.test", Timestamp.from(Instant.now()));
        bearer = "Bearer " + issuer.issue(userId, "PATIENT").accessToken();
    }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM mfa_challenges");
        jdbc.update("DELETE FROM totp_configurations");
        jdbc.update("DELETE FROM magic_link_tokens");
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
    }
    String setup() throws Exception {
        String json = mvc.perform(post("/api/v1/auth/mfa/setup").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        var data = mapper.readTree(json);
        assertThat(data.get("provisioningUri").asText()).startsWith("otpauth://totp/");
        String secret = data.get("sharedSecret").asText();
        assertThat(jdbc.queryForObject("SELECT encrypted_secret FROM totp_configurations WHERE user_id = ?", String.class, userId)).doesNotContain(secret);
        return secret;
    }
    String code(String secret) throws Exception { return new DefaultCodeGenerator().generate(secret, Instant.now().getEpochSecond() / 30); }
    String wrong(String valid) { return valid.equals("000000") ? "111111" : "000000"; }
    void enable(String code) throws Exception {
        mvc.perform(post("/api/v1/auth/mfa/enable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isNoContent());
    }
    String challenge() throws Exception {
        String token = "synthetic-magic";
        jdbc.update("INSERT INTO magic_link_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)", UUID.randomUUID(), userId, RegistrationService.hash(token), Timestamp.from(Instant.now().plusSeconds(60)), Timestamp.from(Instant.now()));
        String json = mvc.perform(post("/api/v1/auth/magic-link/consume").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaRequired").value(true)).andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).get("challengeToken").asText();
    }
    org.springframework.test.web.servlet.ResultActions verify(String token, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/mfa/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"challengeToken\":\"" + token + "\",\"code\":\"" + code + "\"}"));
    }

    @Test void setupEnableChallengeAndDisable() throws Exception {
        mvc.perform(get("/api/v1/auth/mfa/status")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/mfa/status").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/mfa/status").header("Authorization", bearer)).andExpect(jsonPath("$.enabled").value(false));
        String secret = setup();
        String valid = code(secret);
        mvc.perform(post("/api/v1/auth/mfa/enable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + wrong(valid) + "\"}"))
                .andExpect(status().isBadRequest());
        enable(code(secret));
        mvc.perform(get("/api/v1/auth/mfa/status").header("Authorization", bearer)).andExpect(jsonPath("$.enabled").value(true));
        String challenge = challenge();
        verify(challenge, wrong(code(secret))).andExpect(status().isUnauthorized());
        verify(challenge, code(secret)).andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").exists());
        verify(challenge, code(secret)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/mfa/disable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + wrong(code(secret)) + "\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_MFA_CODE"));
        mvc.perform(post("/api/v1/auth/mfa/disable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code(secret) + "\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/auth/mfa/status").header("Authorization", bearer)).andExpect(jsonPath("$.enabled").value(false));
    }

    @Test void challengeLocksAfterFiveFailuresAndRejectsExpiredChallenges() throws Exception {
        String secret = setup(); enable(code(secret)); String challenge = challenge();
        for (int i = 0; i < 5; i++) verify(challenge, wrong(code(secret))).andExpect(status().isUnauthorized());
        verify(challenge, code(secret)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT attempts FROM mfa_challenges", Integer.class)).isEqualTo(5);
        jdbc.update("UPDATE mfa_challenges SET attempts = 0, expires_at = ?", Timestamp.from(Instant.now().minusSeconds(1)));
        verify(challenge, code(secret)).andExpect(status().isUnauthorized());
    }

    @Test void acceptsAdjacentTimeWindow() throws Exception {
        String secret = setup();
        String previous = new DefaultCodeGenerator().generate(secret, Instant.now().getEpochSecond() / 30 - 1);
        enable(previous);
    }
}
