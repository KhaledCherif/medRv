package com.medirdv.profile.integration;

import com.medirdv.profile.core.ProfileException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PatientIdentity {
    private final RestClient client;

    PatientIdentity(@Value("${profile.auth-url}") String authUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(authUrl).requestFactory(factory).build();
    }

    public UUID requirePatient(String authorization) {
        return requireRole(authorization, "PATIENT");
    }

    public UUID requireDoctor(String authorization) {
        return requireRole(authorization, "DOCTOR");
    }

    private UUID requireRole(String authorization, String role) {
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7)
            throw new ProfileException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        try {
            var result = client.get().uri("/api/v1/auth/me").header("Authorization", authorization)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() == 401) throw new ProfileException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Session is invalid or expired.");
                        if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                        return response.bodyTo(CurrentUser.class);
                    });
            if (result == null || result.userId() == null || result.roles() == null || !result.emailVerified()) throw unavailable();
            if (!result.roles().contains(role)) throw new ProfileException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Required role missing.");
            return result.userId();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private ProfileException unavailable() { return new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable."); }
    record CurrentUser(UUID userId, List<String> roles, boolean emailVerified) {}
}
