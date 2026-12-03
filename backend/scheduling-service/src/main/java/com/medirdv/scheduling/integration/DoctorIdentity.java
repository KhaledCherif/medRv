package com.medirdv.scheduling.integration;

import com.medirdv.scheduling.core.ScheduleException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class DoctorIdentity {
    private final RestClient profile;
    DoctorIdentity(@Value("${scheduling.profile-url}") String url) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        profile = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }
    public UUID requireDoctor(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) throw new ScheduleException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        try {
            var result = profile.get().uri("/api/v1/doctors/me").header("Authorization", authorization).exchange((req, response) -> {
                int status = response.getStatusCode().value();
                if (status == 401) throw new ScheduleException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Session is invalid or expired.");
                if (status == 403) throw new ScheduleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctor role required.");
                if (status == 404) throw new ScheduleException(HttpStatus.FORBIDDEN, "PROFILE_REQUIRED", "Complete your doctor profile first.");
                if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                return response.bodyTo(DoctorProfile.class);
            });
            if (result == null || result.doctorId() == null) throw unavailable();
            return result.doctorId();
        } catch (RestClientException ex) { throw unavailable(); }
    }
    private ScheduleException unavailable() { return new ScheduleException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_UNAVAILABLE", "Doctor profile verification is temporarily unavailable."); }
    record DoctorProfile(UUID doctorId) {}
}
