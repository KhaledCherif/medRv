package com.medirdv.gateway.security;

import com.medirdv.gateway.client.AuthProxyClient;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class GatewayAccessFilter extends OncePerRequestFilter {
    private static final String AUTH = "/api/v1/auth";
    private static final Map<String, String> AUTH_METHODS = Map.ofEntries(
            Map.entry(AUTH + "/register", "POST"), Map.entry(AUTH + "/verify-email", "POST"),
            Map.entry(AUTH + "/verify-email/resend", "POST"), Map.entry(AUTH + "/magic-link", "POST"),
            Map.entry(AUTH + "/magic-link/consume", "POST"), Map.entry(AUTH + "/mfa/verify", "POST"),
            Map.entry(AUTH + "/me", "GET"), Map.entry(AUTH + "/logout", "POST"),
            Map.entry(AUTH + "/mfa/status", "GET"), Map.entry(AUTH + "/mfa/setup", "POST"),
            Map.entry(AUTH + "/mfa/enable", "POST"), Map.entry(AUTH + "/mfa/disable", "POST"));
    private static final Set<String> PROTECTED_AUTH = Set.of(AUTH + "/me", AUTH + "/logout",
            AUTH + "/mfa/status", AUTH + "/mfa/setup", AUTH + "/mfa/enable", AUTH + "/mfa/disable");
    private final ClientRateLimiter limiter;
    private final AuthProxyClient auth;

    GatewayAccessFilter(ClientRateLimiter limiter, AuthProxyClient auth) {
        this.limiter = limiter;
        this.auth = auth;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/")) {
            chain.doFilter(request, response);
            return;
        }
        Set<String> allowed = allowedMethods(path);
        if (allowed.isEmpty()) {
            error(response, 404, "NOT_FOUND", "Route not found.");
            return;
        }
        if (!allowed.contains(request.getMethod())) {
            error(response, 405, "METHOD_NOT_ALLOWED", "Method not allowed.");
            return;
        }
        if (!limiter.allow(request.getRemoteAddr(), Instant.now())) {
            error(response, 429, "RATE_LIMITED", "Too many requests. Please try again later.");
            return;
        }
        if (isProtected(path)) {
            String authorization = request.getHeader("Authorization");
            if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) {
                error(response, 401, "UNAUTHORIZED", "Authentication is required.");
                return;
            }
            if (!path.equals(AUTH + "/me") && !validSession(authorization, response)) return;
        }
        HttpServletResponse noCache = new HttpServletResponseWrapper(response) {
            @Override
            public void setHeader(String name, String value) {
                super.setHeader(name, "Cache-Control".equalsIgnoreCase(name) ? "no-store" : value);
            }

            @Override
            public void addHeader(String name, String value) {
                if ("Cache-Control".equalsIgnoreCase(name)) super.setHeader(name, "no-store");
                else super.addHeader(name, value);
            }
        };
        noCache.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, noCache);
    }

    private boolean validSession(String authorization, HttpServletResponse response) throws IOException {
        try {
            var session = auth.forward(HttpMethod.GET, AUTH + "/me", authorization, null, null);
            if (session.getStatusCode().value() == 401) {
                error(response, 401, "UNAUTHORIZED", "Authentication is required.");
                return false;
            }
            if (session.getStatusCode().is2xxSuccessful()) return true;
        } catch (RestClientException ex) {
            // Auth is unavailable; protected requests must fail closed.
        }
        error(response, 503, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
        return false;
    }

    private boolean isProtected(String path) {
        if (path.startsWith(AUTH + "/")) return PROTECTED_AUTH.contains(path);
        return !path.equals("/api/v1/doctors") && !path.equals("/api/v1/specialties")
                && !path.matches("/api/v1/doctors/[^/]+/slots")
                && !(path.matches("/api/v1/doctors/[^/]+") && !path.endsWith("/me"));
    }

    private Set<String> allowedMethods(String path) {
        if (AUTH_METHODS.containsKey(path)) return Set.of(AUTH_METHODS.get(path));
        if (path.equals("/api/v1/patients/me")) return Set.of("GET", "PUT", "PATCH");
        if (path.equals("/api/v1/doctors/me")) return Set.of("GET", "PUT");
        if (path.equals("/api/v1/doctors") || path.equals("/api/v1/specialties")
                || path.matches("/api/v1/doctors/[^/]+") || path.matches("/api/v1/doctors/[^/]+/slots")) return Set.of("GET");
        if (path.equals("/api/v1/schedules")) return Set.of("POST");
        if (path.equals("/api/v1/schedules/me")) return Set.of("GET");
        if (path.matches("/api/v1/schedules/[^/]+")) return Set.of("PUT", "DELETE");
        if (path.equals("/api/v1/appointments")) return Set.of("POST");
        if (path.equals("/api/v1/appointments/eligibility-checks")) return Set.of("GET", "POST");
        if (path.matches("/api/v1/appointments/[^/]+")) return Set.of("GET");
        if (path.matches("/api/v1/appointments/[^/]+/(patient-name|declaration)")) return Set.of("GET");
        if (path.matches("/api/v1/appointments/[^/]+/(confirm|decline|cancel|complete)")) return Set.of("POST");
        if (path.equals("/api/v1/notifications/me")) return Set.of("GET");
        if (path.matches("/api/v1/notifications/[^/]+/read")) return Set.of("PATCH");
        return Set.of();
    }

    private void error(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
