package com.medirdv.auth.workflow;

import com.medirdv.auth.security.TotpCodes;
import com.medirdv.auth.error.MfaUnauthorizedException;
import com.medirdv.auth.api.MfaController;
import com.medirdv.auth.security.MfaSecretCipher;
import com.medirdv.auth.error.InvalidMfaCodeException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaSettingsService {
    private final JdbcTemplate jdbc;
    private final MfaSecretCipher cipher;
    private final TotpCodes codes;
    MfaSettingsService(JdbcTemplate jdbc, MfaSecretCipher cipher, TotpCodes codes) { this.jdbc = jdbc; this.cipher = cipher; this.codes = codes; }

    @Transactional(readOnly = true)
    public boolean status(UUID userId) {
        requireAccount(userId, false);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM totp_configurations WHERE user_id = ? AND enabled = true", Integer.class, userId);
        return count != null && count > 0;
    }

    @Transactional
    public MfaController.Setup setup(UUID userId) {
        String email = requireAccount(userId, true);
        var enabled = jdbc.query("SELECT enabled FROM totp_configurations WHERE user_id = ?", (rs, row) -> rs.getBoolean(1), userId);
        if (!enabled.isEmpty() && enabled.get(0)) throw new InvalidMfaCodeException();
        String secret = codes.generateSecret();
        String encrypted = cipher.encrypt(userId, secret);
        Timestamp expires = Timestamp.from(Instant.now().plusSeconds(600));
        int updated = jdbc.update("UPDATE totp_configurations SET encrypted_secret = ?, enabled = false, setup_expires_at = ? WHERE user_id = ?", encrypted, expires, userId);
        if (updated == 0) jdbc.update("INSERT INTO totp_configurations (user_id, encrypted_secret, enabled, setup_expires_at) VALUES (?, ?, false, ?)", userId, encrypted, expires);
        return new MfaController.Setup(secret, codes.uri(email, secret));
    }

    @Transactional
    public void enable(UUID userId, String code) {
        requireAccount(userId, true);
        var configs = jdbc.query("SELECT encrypted_secret, enabled, setup_expires_at FROM totp_configurations WHERE user_id = ?", (rs, row) -> new Config(rs.getString(1), rs.getBoolean(2), rs.getTimestamp(3).toInstant()), userId);
        if (configs.isEmpty() || configs.get(0).enabled() || !Instant.now().isBefore(configs.get(0).expires()) || !codes.valid(cipher.decrypt(userId, configs.get(0).secret()), code)) throw new InvalidMfaCodeException();
        jdbc.update("UPDATE totp_configurations SET enabled = true WHERE user_id = ?", userId);
    }

    @Transactional
    public void disable(UUID userId, String code) {
        requireAccount(userId, true);
        var secrets = jdbc.query("SELECT encrypted_secret FROM totp_configurations WHERE user_id = ? AND enabled = true", (rs, row) -> rs.getString(1), userId);
        if (secrets.isEmpty() || !codes.valid(cipher.decrypt(userId, secrets.get(0)), code)) throw new InvalidMfaCodeException();
        jdbc.update("DELETE FROM totp_configurations WHERE user_id = ?", userId);
    }

    String requireAccount(UUID userId, boolean lock) {
        var users = jdbc.query("SELECT email FROM auth_users WHERE user_id = ? AND email_verified = true" + (lock ? " FOR UPDATE" : ""), (rs, row) -> rs.getString(1), userId);
        if (users.isEmpty()) throw new MfaUnauthorizedException();
        return users.get(0);
    }

    private record Config(String secret, boolean enabled, Instant expires) { }
}
