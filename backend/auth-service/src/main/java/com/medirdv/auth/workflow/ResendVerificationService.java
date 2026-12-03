package com.medirdv.auth.workflow;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResendVerificationService {
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private final JdbcTemplate jdbc;
    private final RegistrationService registration;

    ResendVerificationService(JdbcTemplate jdbc, RegistrationService registration) {
        this.jdbc = jdbc;
        this.registration = registration;
    }

    @Transactional
    public void resend(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        var users = jdbc.query("SELECT user_id, email_verified FROM auth_users WHERE email = ? FOR UPDATE",
                (rs, row) -> new Account(rs.getObject("user_id", UUID.class), rs.getBoolean("email_verified")), normalized);
        if (users.isEmpty() || users.get(0).verified()) return;
        UUID userId = users.get(0).id();
        Instant now = Instant.now();
        Integer recent = jdbc.queryForObject("SELECT COUNT(*) FROM email_verification_tokens WHERE user_id = ? AND created_at > ?",
                Integer.class, userId, Timestamp.from(now.minus(COOLDOWN)));
        if (recent != null && recent > 0) return;
        registration.sendVerification(userId, normalized, now);
    }

    private record Account(UUID id, boolean verified) { }
}
