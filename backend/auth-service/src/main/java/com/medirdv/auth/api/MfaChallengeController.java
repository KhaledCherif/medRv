package com.medirdv.auth.api;

import com.medirdv.auth.workflow.MfaChallengeService;
import com.medirdv.auth.error.MfaUnauthorizedException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;

@RestController
class MfaChallengeController {
    private final MfaChallengeService service;
    MfaChallengeController(MfaChallengeService service) { this.service = service; }
    @PostMapping("/api/v1/auth/mfa/verify")
    MagicLinkController.TokenResponse verify(@RequestBody Request request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (request.challengeToken() == null || request.challengeToken().isBlank()) throw new MfaUnauthorizedException();
        return service.verify(request.challengeToken(), request.code());
    }
    record Request(String challengeToken, String code) {
        @Override public String toString() { return "MfaVerification[REDACTED]"; }
    }
}
