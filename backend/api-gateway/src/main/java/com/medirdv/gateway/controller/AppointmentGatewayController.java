package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.AppointmentProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
class AppointmentGatewayController {
    private final AuthProxyClient auth;
    private final AppointmentProxyClient appointments;
    private final ClientRateLimiter limiter;
    AppointmentGatewayController(AuthProxyClient auth, AppointmentProxyClient appointments, ClientRateLimiter limiter) { this.auth = auth; this.appointments = appointments; this.limiter = limiter; }
    @RequestMapping({"/api/v1/appointments", "/api/v1/appointments/{id}", "/api/v1/appointments/{id}/{action}"})
    ResponseEntity<byte[]> route(HttpServletRequest request, @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestHeader(value = "Idempotency-Key", required = false) String key, @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
            @RequestBody(required = false) byte[] body) {
        String path = request.getRequestURI(), method = request.getMethod();
        boolean valid = (method.equals("POST") && (path.equals("/api/v1/appointments") || path.equals("/api/v1/appointments/eligibility-checks") || path.matches("/api/v1/appointments/[^/]+/(confirm|decline|cancel|complete)"))) ||
                (method.equals("GET") && (path.matches("/api/v1/appointments/[^/]+") || path.matches("/api/v1/appointments/[^/]+/(patient-name|declaration)")));
        if (!valid) return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method not allowed.");
        if (!limiter.allow(request.getRemoteAddr(), Instant.now())) return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please try again later.");
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
        try {
            var session = auth.forward(HttpMethod.GET, "/api/v1/auth/me", authorization, null, null);
            if (session.getStatusCode().value() == 401) return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.");
            if (!session.getStatusCode().is2xxSuccessful()) return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
        } catch (RestClientException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable."); }
        try { return appointments.forward(HttpMethod.valueOf(method), path, request.getQueryString(), authorization, key, body, contentType); }
        catch (RestClientException | IllegalArgumentException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, "APPOINTMENT_UNAVAILABLE", "Appointment service is temporarily unavailable."); }
    }
    private ResponseEntity<byte[]> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore()).body(("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
