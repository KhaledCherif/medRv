package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;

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

    PatientIdentity(@Value("${appointment.auth-url:http://127.0.0.1:8081}") String authUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(authUrl).requestFactory(factory).build();
    }

    public UUID requirePatient(String authorization) {
        var user = authenticate(authorization);
        if (!user.roles().contains("PATIENT"))
            throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Patient role required.");
        return user.userId();
    }

    public CurrentUser authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7)
            throw new AppointmentException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        try {
            var user = client.get().uri("/api/v1/auth/me").header("Authorization", authorization).exchange((request, response) -> {
                if (response.getStatusCode().value() == 401)
                    throw new AppointmentException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Session is invalid or expired.");
                if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                return response.bodyTo(CurrentUser.class);
            });
            if (user == null || user.userId() == null || user.roles() == null || !user.emailVerified()) throw unavailable();
            return user;
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private static AppointmentException unavailable() {
        return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
    }

    public record CurrentUser(UUID userId, List<String> roles, boolean emailVerified) {}
}
