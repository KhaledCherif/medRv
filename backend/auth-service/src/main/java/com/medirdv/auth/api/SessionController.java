package com.medirdv.auth.api;

import com.medirdv.auth.error.MfaUnauthorizedException;

import jakarta.servlet.http.HttpServletResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
class SessionController {
    private final JdbcTemplate jdbc;
    SessionController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/me")
    CurrentUser me(@AuthenticationPrincipal Jwt jwt, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        UUID id = UUID.fromString(jwt.getSubject());
        var users = jdbc.query("SELECT email, role, email_verified FROM auth_users WHERE user_id = ? AND email_verified = true",
                (rs, row) -> new CurrentUser(id, rs.getString(1), List.of(rs.getString(2)), rs.getBoolean(3)), id);
        if (users.isEmpty()) throw new MfaUnauthorizedException();
        return users.get(0);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt) {
        Timestamp now = Timestamp.from(Instant.now());
        int changed = jdbc.update("UPDATE access_sessions SET revoked_at = ? WHERE session_id = ? AND user_id = ? AND revoked_at IS NULL AND expires_at > ?", now, UUID.fromString(jwt.getId()), UUID.fromString(jwt.getSubject()), now);
        if (changed != 1) throw new MfaUnauthorizedException();
    }
    record CurrentUser(UUID userId, String email, List<String> roles, boolean emailVerified) {
        @Override public String toString() { return "CurrentUser[email=REDACTED]"; }
    }
}
