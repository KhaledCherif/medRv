package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PatientContactClient {
    private final String url, secret;
    private final RestClient client;
    PatientContactClient(@Value("${appointment.profile-url:http://127.0.0.1:8082}") String url, @Value("${appointment.profile-secret:}") String secret) {
        this.url = url; this.secret = secret;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().requestFactory(factory).build();
    }
    public Contact get(UUID appointmentId, UUID patientId) {
        try {
            URI base = URI.create(url);
            if (!("https".equals(base.getScheme()) || ("http".equals(base.getScheme()) && (Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) || "localhost".equals(base.getHost()) || "127.0.0.1".equals(base.getHost()) || "[::1]".equals(base.getHost())))) || secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new IllegalStateException();
            var result = client.get().uri(url + "/api/v1/internal/patients/" + patientId + "/display-name").header("Authorization", "Bearer " + secret).retrieve().body(ProfileContact.class);
            if (result == null || result.displayName() == null || result.displayName().isBlank()) throw new IllegalStateException();
            return new Contact(appointmentId, result.displayName(), result.phone());
        } catch (Exception ex) { throw new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_UNAVAILABLE", "Patient contact is temporarily unavailable."); }
    }
    record ProfileContact(String displayName, String phone) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Contact(UUID appointmentId, String displayName, String phone) {}
}
