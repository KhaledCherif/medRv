package com.medirdv.auth.workflow;

import com.medirdv.auth.mail.VerificationMailer;
import com.medirdv.auth.error.DuplicateAccountException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private final JdbcTemplate jdbc;
    private final VerificationMailer mailer;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    RegistrationService(JdbcTemplate jdbc, VerificationMailer mailer,
                        @Value("${auth.verification-validity}") Duration validity) {
        if (validity.isZero() || validity.isNegative()) throw new IllegalArgumentException("Verification validity must be positive");
        this.jdbc = jdbc;
        this.mailer = mailer;
        this.validity = validity;
    }

    @Transactional
    public void register(String email, String role) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        try {
            jdbc.update("INSERT INTO auth_users (user_id, email, role, email_verified, created_at) VALUES (?, ?, ?, false, ?)",
                    userId, normalized, role, java.sql.Timestamp.from(now));
        } catch (DuplicateKeyException ex) {
            throw new DuplicateAccountException();
        }
        sendVerification(userId, normalized, now);
    }

    void sendVerification(UUID userId, String normalized, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO email_verification_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), userId, hash(token), java.sql.Timestamp.from(now.plus(validity)), java.sql.Timestamp.from(now));
        mailer.sendVerification(normalized, token);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
