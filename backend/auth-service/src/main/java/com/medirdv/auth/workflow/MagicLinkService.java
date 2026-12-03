package com.medirdv.auth.workflow;

import com.medirdv.auth.error.AccountNotFoundException;
import com.medirdv.auth.mail.VerificationMailer;
import com.medirdv.auth.error.InvalidMagicLinkException;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MagicLinkService {
    private final JdbcTemplate jdbc;
    private final VerificationMailer mailer;
    private final AccessTokenIssuer issuer;
    private final MfaChallengeService mfa;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    MagicLinkService(JdbcTemplate jdbc, VerificationMailer mailer, AccessTokenIssuer issuer, MfaChallengeService mfa,
                     @Value("${auth.magic-link-validity}") Duration validity) {
        if (validity.isNegative() || validity.isZero()) throw new IllegalArgumentException("Magic link validity must be positive");
        this.jdbc = jdbc; this.mailer = mailer; this.issuer = issuer; this.mfa = mfa; this.validity = validity;
    }

    @Transactional
    public void request(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        var users = jdbc.query("SELECT user_id, email_verified FROM auth_users WHERE email = ?",
                (rs, row) -> new Account(rs.getObject("user_id", UUID.class), rs.getBoolean("email_verified")), normalized);
        if (users.isEmpty()) throw new AccountNotFoundException();
        if (!users.get(0).verified()) return;
        issuer.requireConfigured();
        byte[] randomBytes = new byte[32]; random.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        Instant now = Instant.now();
        jdbc.update("INSERT INTO magic_link_tokens (token_id, user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), users.get(0).id(), RegistrationService.hash(token), Timestamp.from(now.plus(validity)), Timestamp.from(now));
        mailer.sendMagicLink(normalized, token);
    }

    @Transactional
    public Object consume(String token) {
        String hash = RegistrationService.hash(token);
        Timestamp now = Timestamp.from(Instant.now());
        int consumed = jdbc.update("UPDATE magic_link_tokens SET used_at = ? WHERE token_hash = ? AND used_at IS NULL AND expires_at > ? AND EXISTS (SELECT 1 FROM auth_users WHERE auth_users.user_id = magic_link_tokens.user_id AND email_verified = true)", now, hash, now);
        if (consumed != 1) throw new InvalidMagicLinkException();
        UUID userId = jdbc.queryForObject("SELECT user_id FROM magic_link_tokens WHERE token_hash = ?", UUID.class, hash);
        String role = jdbc.queryForObject("SELECT role FROM auth_users WHERE user_id = ? AND email_verified = true FOR UPDATE", String.class, userId);
        return mfa.issueOrSignIn(userId, role);
    }

    private record Account(UUID id, boolean verified) { }
}
