package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
class AuthGatewayController {
    private static final String PREFIX = "/api/v1/auth";
    private static final Map<String, String> ROUTES = Map.ofEntries(
            Map.entry(PREFIX + "/register", "POST"), Map.entry(PREFIX + "/verify-email", "POST"),
            Map.entry(PREFIX + "/verify-email/resend", "POST"), Map.entry(PREFIX + "/magic-link", "POST"),
            Map.entry(PREFIX + "/magic-link/consume", "POST"), Map.entry(PREFIX + "/mfa/verify", "POST"),
            Map.entry(PREFIX + "/me", "GET"), Map.entry(PREFIX + "/logout", "POST"),
            Map.entry(PREFIX + "/mfa/status", "GET"), Map.entry(PREFIX + "/mfa/setup", "POST"),
            Map.entry(PREFIX + "/mfa/enable", "POST"), Map.entry(PREFIX + "/mfa/disable", "POST"));
    private static final Set<String> PROTECTED = Set.of(PREFIX + "/me", PREFIX + "/logout", PREFIX + "/mfa/status", PREFIX + "/mfa/setup", PREFIX + "/mfa/enable", PREFIX + "/mfa/disable");
    private final AuthProxyClient auth;
    private final ClientRateLimiter limiter;
    AuthGatewayController(AuthProxyClient auth, ClientRateLimiter limiter) { this.auth = auth; this.limiter = limiter; }

    @RequestMapping(PREFIX + "/**")
    ResponseEntity<byte[]> route(HttpServletRequest request, @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                 @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
                                 @RequestBody(required = false) byte[] body) {
        String path = request.getRequestURI();
        String allowed = ROUTES.get(path);
        if (allowed == null) return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Route not found.");
        if (!allowed.equals(request.getMethod())) return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method not allowed.");
        if (!limiter.allow(request.getRemoteAddr(), Instant.now())) return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please try again later.");
        if (PROTECTED.contains(path) && (authorization == null || !authorization.startsWith("Bearer "))) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
        try {
            if (PROTECTED.contains(path) && !path.equals(PREFIX + "/me")) {
                var session = auth.forward(HttpMethod.GET, PREFIX + "/me", authorization, null, null);
                if (session.getStatusCode().value() == 401) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
                if (!session.getStatusCode().is2xxSuccessful()) return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
            }
            return auth.forward(HttpMethod.valueOf(request.getMethod()), path, authorization, body, contentType);
        } catch (RestClientException | IllegalArgumentException ex) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
        }
    }

    private ResponseEntity<byte[]> error(HttpStatus status, String code, String message) {
        byte[] body = ("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).cacheControl(org.springframework.http.CacheControl.noStore()).body(body);
    }
}
