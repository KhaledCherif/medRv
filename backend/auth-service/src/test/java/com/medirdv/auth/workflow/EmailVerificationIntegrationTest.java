package com.medirdv.auth.workflow;

import com.medirdv.auth.error.InvalidVerificationTokenException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class EmailVerificationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EmailVerificationService service;
    private UUID userId;
    private static final String TOKEN = "synthetic-token";

    @BeforeEach void prepare() {
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
        userId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, ?, false, ?)",
                userId, "test@example.test", "PATIENT", Timestamp.from(Instant.now()));
    }

    private void addToken(Instant expiresAt) {
        jdbc.update("INSERT INTO email_verification_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), userId, RegistrationService.hash(TOKEN), Timestamp.from(expiresAt), Timestamp.from(Instant.now()));
    }

    private boolean verified() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT email_verified FROM auth_users WHERE user_id = ?", Boolean.class, userId));
    }

    @Test void verifiesOnceAndRejectsReuse() throws Exception {
        addToken(Instant.now().plusSeconds(60));
        String body = "{\"token\":\"" + TOKEN + "\"}";
        mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        assertThat(verified()).isTrue();
        assertThat(jdbc.queryForObject("SELECT used_at FROM email_verification_tokens", Timestamp.class)).isNotNull();
        mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TOKEN"));
    }

    @Test void rejectsExpiredUnknownAndMissingTokensWithoutVerifying() throws Exception {
        addToken(Instant.now().minusSeconds(1));
        for (String body : new String[] {"{\"token\":\"synthetic-token\"}", "{\"token\":\"unknown\"}", "{}", "{\"token\":\"\"}"}) {
            mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TOKEN"));
        }
        assertThat(verified()).isFalse();
        assertThat(jdbc.queryForObject("SELECT used_at FROM email_verification_tokens", Timestamp.class)).isNull();
    }

    @Test void concurrentRequestsCanConsumeTokenOnlyOnce() throws Exception {
        addToken(Instant.now().plusSeconds(60));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task = () -> {
                start.await();
                try { service.verify(TOKEN); return true; }
                catch (InvalidVerificationTokenException ex) { return false; }
            };
            Future<Boolean> first = executor.submit(task);
            Future<Boolean> second = executor.submit(task);
            start.countDown();
            assertThat((first.get() ? 1 : 0) + (second.get() ? 1 : 0)).isEqualTo(1);
            assertThat(verified()).isTrue();
        } finally { executor.shutdownNow(); }
    }
}
