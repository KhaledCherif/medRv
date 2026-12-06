package com.medirdv.auth.api;

import com.medirdv.auth.security.MagicLinkRateLimiter;
import com.medirdv.auth.error.TooManyMfaAttemptsException;
import com.medirdv.auth.error.InvalidDisableCodeException;
import com.medirdv.auth.workflow.MfaSettingsService;
import com.medirdv.auth.error.InvalidMfaCodeException;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

@RestController
@RequestMapping("/api/v1/auth/mfa")
public class MfaController {
    private final MfaSettingsService settings;
    private final MagicLinkRateLimiter limiter;
    MfaController(MfaSettingsService settings, MagicLinkRateLimiter limiter) {
        this.settings = settings; this.limiter = limiter;
    }

    @GetMapping("/status")
    Status status(@AuthenticationPrincipal Jwt jwt) {
        return new Status(settings.status(UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/setup")
    Setup setup(@AuthenticationPrincipal Jwt jwt, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        UUID id = UUID.fromString(jwt.getSubject()); limit(id); return settings.setup(id);
    }

    @PostMapping("/enable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enable(@AuthenticationPrincipal Jwt jwt, @RequestBody Code request) {
        UUID id = UUID.fromString(jwt.getSubject()); limit(id); settings.enable(id, request.code());
    }

    @PostMapping("/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void disable(@AuthenticationPrincipal Jwt jwt, @RequestBody Code request) {
        UUID id = UUID.fromString(jwt.getSubject()); limit(id);
        try { settings.disable(id, request.code()); } catch (InvalidMfaCodeException ex) { throw new InvalidDisableCodeException(); }
    }

    private void limit(UUID id) {
        if (!limiter.allow("mfa-settings:" + id, Instant.now())) throw new TooManyMfaAttemptsException();
    }
    record Status(boolean enabled) { }
    public record Setup(String sharedSecret, String provisioningUri) {
        @Override public String toString() { return "Setup[REDACTED]"; }
    }
    record Code(String code) {
        @Override public String toString() { return "Code[REDACTED]"; }
    }
    public record Challenge(boolean mfaRequired, String challengeToken, long expiresIn) {
        @Override public String toString() { return "Challenge[challengeToken=REDACTED]"; }
    }
}
