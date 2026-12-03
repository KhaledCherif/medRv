package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.SchedulingProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
class SchedulingGatewayController {
    private final AuthProxyClient auth;
    private final SchedulingProxyClient scheduling;
    private final ClientRateLimiter limiter;
    SchedulingGatewayController(AuthProxyClient auth, SchedulingProxyClient scheduling, ClientRateLimiter limiter) { this.auth = auth; this.scheduling = scheduling; this.limiter = limiter; }

    @RequestMapping({"/api/v1/schedules", "/api/v1/schedules/{scheduleId}", "/api/v1/doctors/{doctorId}/slots"})
    ResponseEntity<byte[]> route(HttpServletRequest request, @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType, @RequestBody(required = false) byte[] body) {
        String path = request.getRequestURI(), method = request.getMethod();
        boolean isPublic = path.startsWith("/api/v1/doctors/") && path.endsWith("/slots");
        Set<String> allowed = isPublic || path.equals("/api/v1/schedules/me") ? Set.of("GET") : path.equals("/api/v1/schedules") ? Set.of("POST") : Set.of("PUT", "DELETE");
        if (!allowed.contains(method)) return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method not allowed.");
        if (!limiter.allow(request.getRemoteAddr(), Instant.now())) return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please try again later.");
        if (!isPublic) {
            if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
            try {
                var session = auth.forward(HttpMethod.GET, "/api/v1/auth/me", authorization, null, null);
                if (session.getStatusCode().value() == 401) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
                if (!session.getStatusCode().is2xxSuccessful()) return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
            } catch (RestClientException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable."); }
        }
        try { return scheduling.forward(HttpMethod.valueOf(method), path, request.getQueryString(), authorization, body, contentType); }
        catch (RestClientException | IllegalArgumentException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Scheduling is temporarily unavailable."); }
    }
    private ResponseEntity<byte[]> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore()).body(("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
