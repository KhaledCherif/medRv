package com.medirdv.notification.integration;

import com.medirdv.notification.core.NotificationException;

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
public class NotificationIdentity {
    private final RestClient client;

    NotificationIdentity(@Value("${notification.auth-url}") String authUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(authUrl).requestFactory(factory).build();
    }

    public UUID requireUser(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7)
            throw new NotificationException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        try {
            var result = client.get().uri("/api/v1/auth/me").header("Authorization", authorization)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() == 401) throw new NotificationException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Session is invalid or expired.");
                        if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                        return response.bodyTo(CurrentUser.class);
                    });
            if (result == null || result.userId() == null || result.roles() == null || !result.emailVerified()) throw unavailable();
            return result.userId();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private NotificationException unavailable() { return new NotificationException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable."); }
    record CurrentUser(UUID userId, List<String> roles, boolean emailVerified) {}
}
