package com.medirdv.auth.api;

import com.medirdv.auth.security.MagicLinkRateLimiter;
import com.medirdv.auth.workflow.AuthenticatedUser;
import com.medirdv.auth.error.TooManyMfaAttemptsException;
import com.medirdv.auth.error.InvalidDisableCodeException;
import com.medirdv.auth.workflow.MfaSettingsService;
import com.medirdv.auth.error.InvalidMfaCodeException;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/mfa")
public class MfaController {
    private final AuthenticatedUser authenticated;
    private final MfaSettingsService settings;
    private final MagicLinkRateLimiter limiter;
    MfaController(AuthenticatedUser authenticated, MfaSettingsService settings, MagicLinkRateLimiter limiter) {
        this.authenticated = authenticated; this.settings = settings; this.limiter = limiter;
    }

    @GetMapping("/status")
    Status status(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return new Status(settings.status(authenticated.fromHeader(authorization)));
    }

    @PostMapping("/setup")
    Setup setup(@RequestHeader(value = "Authorization", required = false) String authorization, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        UUID id = authenticated.fromHeader(authorization); limit(id); return settings.setup(id);
    }

    @PostMapping("/enable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enable(@RequestHeader(value = "Authorization", required = false) String authorization, @RequestBody Code request) {
        UUID id = authenticated.fromHeader(authorization); limit(id); settings.enable(id, request.code());
    }

    @PostMapping("/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void disable(@RequestHeader(value = "Authorization", required = false) String authorization, @RequestBody Code request) {
        UUID id = authenticated.fromHeader(authorization); limit(id);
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
