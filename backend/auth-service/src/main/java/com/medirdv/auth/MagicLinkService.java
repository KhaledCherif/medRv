package com.medirdv.auth;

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
class MagicLinkService {
    private final JdbcTemplate jdbc;
    private final VerificationMailer mailer;
    private final AccessTokenIssuer issuer;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    MagicLinkService(JdbcTemplate jdbc, VerificationMailer mailer, AccessTokenIssuer issuer,
                     @Value("${auth.magic-link-validity}") Duration validity) {
        if (validity.isNegative() || validity.isZero()) throw new IllegalArgumentException("Magic link validity must be positive");
        this.jdbc = jdbc; this.mailer = mailer; this.issuer = issuer; this.validity = validity;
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
    public MagicLinkController.TokenResponse consume(String token) {
        String hash = RegistrationService.hash(token);
        Timestamp now = Timestamp.from(Instant.now());
        int consumed = jdbc.update("UPDATE magic_link_tokens SET used_at = ? WHERE token_hash = ? AND used_at IS NULL AND expires_at > ? AND EXISTS (SELECT 1 FROM auth_users WHERE auth_users.user_id = magic_link_tokens.user_id AND email_verified = true)", now, hash, now);
        if (consumed != 1) throw new InvalidMagicLinkException();
        return jdbc.queryForObject("SELECT u.user_id, u.role FROM auth_users u JOIN magic_link_tokens t ON t.user_id = u.user_id WHERE t.token_hash = ?",
                (rs, row) -> issuer.issue(rs.getObject("user_id", UUID.class), rs.getString("role")), hash);
    }

    private record Account(UUID id, boolean verified) { }
}
