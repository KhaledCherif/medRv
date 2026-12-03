package com.medirdv.auth.workflow;

import com.medirdv.auth.error.InvalidVerificationTokenException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmailVerificationService {
    private final JdbcTemplate jdbc;

    EmailVerificationService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void verify(String token) {
        String hash = RegistrationService.hash(token);
        Timestamp now = Timestamp.from(Instant.now());
        int consumed = jdbc.update("UPDATE email_verification_tokens SET used_at = ? WHERE token_hash = ? AND used_at IS NULL AND expires_at > ?", now, hash, now);
        if (consumed != 1) throw new InvalidVerificationTokenException();
        UUID userId = jdbc.queryForObject("SELECT user_id FROM email_verification_tokens WHERE token_hash = ?", UUID.class, hash);
        if (jdbc.update("UPDATE auth_users SET email_verified = true WHERE user_id = ?", userId) != 1) {
            throw new IllegalStateException("Verification account unavailable");
        }
    }
}
