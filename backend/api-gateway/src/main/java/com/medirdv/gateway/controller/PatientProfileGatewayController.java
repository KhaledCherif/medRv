package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.ProfileProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
class PatientProfileGatewayController {
    private final AuthProxyClient auth;
    private final ProfileProxyClient profile;
    private final ClientRateLimiter limiter;
    PatientProfileGatewayController(AuthProxyClient auth, ProfileProxyClient profile, ClientRateLimiter limiter) {
        this.auth = auth; this.profile = profile; this.limiter = limiter;
    }

    @RequestMapping("/api/v1/patients/me")
    ResponseEntity<byte[]> route(HttpServletRequest request, @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
                                @RequestBody(required = false) byte[] body) {
        if (!Set.of("GET", "PUT", "PATCH").contains(request.getMethod())) return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method not allowed.");
        if (!limiter.allow(request.getRemoteAddr(), Instant.now())) return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please try again later.");
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
        try {
            var session = auth.forward(HttpMethod.GET, "/api/v1/auth/me", authorization, null, null);
            if (session.getStatusCode().value() == 401) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
            if (!session.getStatusCode().is2xxSuccessful()) return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
        } catch (RestClientException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable."); }
        try { return profile.forward(HttpMethod.valueOf(request.getMethod()), authorization, body, contentType); }
        catch (RestClientException | IllegalArgumentException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_UNAVAILABLE", "Profile is temporarily unavailable."); }
    }
    private ResponseEntity<byte[]> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore())
                .body(("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
