package com.medirdv.auth.workflow;

import com.medirdv.auth.mail.VerificationMailer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean VerificationMailer mailer;

    @BeforeEach void clean() {
        jdbc.update("DELETE FROM email_verification_tokens");
        jdbc.update("DELETE FROM auth_users");
        reset(mailer);
    }

    @Test void createsUnverifiedAccountAndStoresOnlyTokenHash() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"User@Example.test\",\"initialRole\":\"PATIENT\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.message").exists());
        assertThat(jdbc.queryForObject("SELECT email FROM auth_users", String.class)).isEqualTo("user@example.test");
        assertThat(jdbc.queryForObject("SELECT email_verified FROM auth_users", Boolean.class)).isFalse();
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendVerification(org.mockito.ArgumentMatchers.eq("user@example.test"), token.capture());
        assertThat(jdbc.queryForObject("SELECT token_hash FROM email_verification_tokens", String.class))
                .isEqualTo(RegistrationService.hash(token.getValue())).isNotEqualTo(token.getValue());
    }

    @Test void rejectsDuplicateNormalizedEmailAndInvalidRole() throws Exception {
        String valid = "{\"email\":\"user@example.test\",\"initialRole\":\"DOCTOR\"}";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(valid)).andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"USER@example.test\",\"initialRole\":\"PATIENT\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"user@example.test\",\"initialRole\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"invalid\",\"initialRole\":\"PATIENT\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test void deliveryFailureRollsBackAccountAndToken() throws Exception {
        doThrow(new IllegalStateException("synthetic failure")).when(mailer).sendVerification(anyString(), anyString());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"user@example.test\",\"initialRole\":\"PATIENT\"}"))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("REGISTRATION_FAILED"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_users", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verification_tokens", Integer.class)).isZero();
    }
}
