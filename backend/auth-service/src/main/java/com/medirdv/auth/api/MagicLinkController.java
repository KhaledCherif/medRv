package com.medirdv.auth.api;

import com.medirdv.auth.security.MagicLinkRateLimiter;
import com.medirdv.auth.workflow.MagicLinkService;
import com.medirdv.auth.error.TooManyMagicLinkRequestsException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/magic-link")
public class MagicLinkController {
    private final MagicLinkService service;
    private final MagicLinkRateLimiter limiter;

    MagicLinkController(MagicLinkService service, MagicLinkRateLimiter limiter) { this.service = service; this.limiter = limiter; }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    RegistrationController.AcceptedMessage request(@Valid @RequestBody Request request, HttpServletRequest http) {
        if (!limiter.allow(http.getRemoteAddr(), Instant.now())) throw new TooManyMagicLinkRequestsException();
        service.request(request.email());
        return new RegistrationController.AcceptedMessage("If the account is verified, a sign-in link will be sent.");
    }

    @PostMapping("/consume")
    Object consume(@Valid @RequestBody Consume request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return service.consume(request.token());
    }

    record Request(@NotBlank @Email @Size(max = 254) @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email) { }
    record Consume(@NotEmpty String token) {
        @Override public String toString() { return "Consume[token=REDACTED]"; }
    }
    public record TokenResponse(String accessToken, String tokenType, long expiresIn, UUID userId, List<String> roles) {
        @Override public String toString() { return "TokenResponse[accessToken=REDACTED, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]"; }
    }
}
