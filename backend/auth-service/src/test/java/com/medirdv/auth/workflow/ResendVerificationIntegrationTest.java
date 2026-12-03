package com.medirdv.auth.workflow;

import com.medirdv.auth.mail.VerificationMailer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ResendVerificationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean VerificationMailer mailer;
    UUID userId;

    @BeforeEach void prepare() {
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
        reset(mailer);
        userId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, 'PATIENT', false, ?)", userId, "user@example.test", Timestamp.from(Instant.now()));
    }

    private org.springframework.test.web.servlet.ResultActions request(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/verify-email/resend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    @Test void sendsOnceAndSilentlyAppliesCooldown() throws Exception {
        request("USER@example.test").andExpect(status().isAccepted());
        request("user@example.test").andExpect(status().isAccepted());
        verify(mailer, times(1)).sendVerification(eq("user@example.test"), anyString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verification_tokens", Integer.class)).isEqualTo(1);
        jdbc.update("UPDATE email_verification_tokens SET created_at = ?", Timestamp.from(Instant.now().minusSeconds(61)));
        request("user@example.test").andExpect(status().isAccepted());
        verify(mailer, times(2)).sendVerification(eq("user@example.test"), anyString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE used_at IS NULL", Integer.class)).isEqualTo(2);
    }

    @Test void unknownAndVerifiedAccountsGetSameAcceptedResponse() throws Exception {
        String unknown = request("missing@example.test").andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        jdbc.update("UPDATE auth_users SET email_verified = true WHERE user_id = ?", userId);
        String verified = request("user@example.test").andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        assertThat(verified).isEqualTo(unknown);
        verifyNoInteractions(mailer);
        request("bad").andExpect(status().isBadRequest());
    }

    @Test void failedDeliveryRollsBackNewToken() throws Exception {
        doThrow(new IllegalStateException("synthetic failure")).when(mailer).sendVerification(anyString(), anyString());
        request("user@example.test").andExpect(status().isInternalServerError());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verification_tokens", Integer.class)).isZero();
    }
}
