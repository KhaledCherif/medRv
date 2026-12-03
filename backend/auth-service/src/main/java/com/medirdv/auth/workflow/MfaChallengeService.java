package com.medirdv.auth.workflow;

import com.medirdv.auth.security.TotpCodes;
import com.medirdv.auth.error.MfaUnauthorizedException;
import com.medirdv.auth.api.MfaController;
import com.medirdv.auth.security.MfaSecretCipher;
import com.medirdv.auth.api.MagicLinkController;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaChallengeService {
    private final JdbcTemplate jdbc;
    private final MfaSecretCipher cipher;
    private final TotpCodes codes;
    private final AccessTokenIssuer issuer;
    private final Duration validity;
    private final SecureRandom random = new SecureRandom();

    MfaChallengeService(JdbcTemplate jdbc, MfaSecretCipher cipher, TotpCodes codes, AccessTokenIssuer issuer,
                        @Value("${auth.mfa-challenge-validity}") Duration validity) {
        if (validity.isNegative() || validity.isZero() || validity.toSeconds() < 1) throw new IllegalArgumentException("MFA challenge validity must be positive");
        this.jdbc = jdbc; this.cipher = cipher; this.codes = codes; this.issuer = issuer; this.validity = validity;
    }

    Object issueOrSignIn(UUID userId, String role) {
        Integer enabled = jdbc.queryForObject("SELECT COUNT(*) FROM totp_configurations WHERE user_id = ? AND enabled = true", Integer.class, userId);
        if (enabled == null || enabled == 0) return issuer.issue(userId, role);
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO mfa_challenges (challenge_id, user_id, token_hash, expires_at, attempts) VALUES (?, ?, ?, ?, 0)",
                UUID.randomUUID(), userId, RegistrationService.hash(token), Timestamp.from(Instant.now().plus(validity)));
        return new MfaController.Challenge(true, token, validity.toSeconds());
    }

    @Transactional(noRollbackFor = MfaUnauthorizedException.class)
    public MagicLinkController.TokenResponse verify(String token, String code) {
        String hash = RegistrationService.hash(token);
        var rows = jdbc.query("SELECT user_id, expires_at, used_at, attempts FROM mfa_challenges WHERE token_hash = ? FOR UPDATE",
                (rs, row) -> new Challenge(rs.getObject(1, UUID.class), rs.getTimestamp(2).toInstant(), rs.getTimestamp(3) != null, rs.getInt(4)), hash);
        if (rows.isEmpty()) throw new MfaUnauthorizedException();
        Challenge challenge = rows.get(0);
        if (challenge.used() || challenge.attempts() >= 5 || !Instant.now().isBefore(challenge.expires())) throw new MfaUnauthorizedException();
        var accounts = jdbc.query("SELECT role FROM auth_users WHERE user_id = ? AND email_verified = true FOR UPDATE", (rs, row) -> rs.getString(1), challenge.userId());
        var secrets = jdbc.query("SELECT encrypted_secret FROM totp_configurations WHERE user_id = ? AND enabled = true", (rs, row) -> rs.getString(1), challenge.userId());
        if (accounts.isEmpty() || secrets.isEmpty() || !codes.valid(cipher.decrypt(challenge.userId(), secrets.get(0)), code)) {
            jdbc.update("UPDATE mfa_challenges SET attempts = attempts + 1 WHERE token_hash = ?", hash);
            throw new MfaUnauthorizedException();
        }
        MagicLinkController.TokenResponse result = issuer.issue(challenge.userId(), accounts.get(0));
        jdbc.update("UPDATE mfa_challenges SET used_at = ? WHERE token_hash = ?", Timestamp.from(Instant.now()), hash);
        return result;
    }
    private record Challenge(UUID userId, Instant expires, boolean used, int attempts) { }
}
