package com.medirdv.auth.api;

import com.medirdv.auth.error.MfaUnauthorizedException;
import com.medirdv.auth.workflow.AuthenticatedUser;

import jakarta.servlet.http.HttpServletResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
class SessionController {
    private final AuthenticatedUser authenticated;
    private final JdbcTemplate jdbc;
    SessionController(AuthenticatedUser authenticated, JdbcTemplate jdbc) { this.authenticated = authenticated; this.jdbc = jdbc; }

    @GetMapping("/me")
    CurrentUser me(@RequestHeader(value = "Authorization", required = false) String authorization, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        UUID id = authenticated.fromHeader(authorization);
        var users = jdbc.query("SELECT email, role, email_verified FROM auth_users WHERE user_id = ? AND email_verified = true",
                (rs, row) -> new CurrentUser(id, rs.getString(1), List.of(rs.getString(2)), rs.getBoolean(3)), id);
        if (users.isEmpty()) throw new MfaUnauthorizedException();
        return users.get(0);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        var session = authenticated.sessionFromHeader(authorization);
        Timestamp now = Timestamp.from(Instant.now());
        int changed = jdbc.update("UPDATE access_sessions SET revoked_at = ? WHERE session_id = ? AND user_id = ? AND revoked_at IS NULL AND expires_at > ?", now, session.sessionId(), session.userId(), now);
        if (changed != 1) throw new MfaUnauthorizedException();
    }
    record CurrentUser(UUID userId, String email, List<String> roles, boolean emailVerified) {
        @Override public String toString() { return "CurrentUser[email=REDACTED]"; }
    }
}
