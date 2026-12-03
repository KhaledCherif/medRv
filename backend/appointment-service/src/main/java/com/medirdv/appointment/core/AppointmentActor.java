package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.PatientIdentity;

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
public class AppointmentActor {
    private final PatientIdentity identity;
    private final RestClient profile;

    AppointmentActor(PatientIdentity identity, @Value("${appointment.profile-url:http://127.0.0.1:8082}") String url) {
        this.identity = identity;
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.profile = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public Actor require(String authorization) {
        var user = identity.authenticate(authorization);
        if (user.roles().contains("PATIENT")) return new Actor("PATIENT", user.userId());
        if (!user.roles().contains("DOCTOR")) throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Patient or doctor role required.");
        try {
            var doctor = profile.get().uri("/api/v1/doctors/me").header("Authorization", authorization).exchange((req, response) -> {
                int status = response.getStatusCode().value();
                if (status == 401) throw new AppointmentException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Session is invalid or expired.");
                if (status == 403) throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctor role required.");
                if (status == 404) throw new AppointmentException(HttpStatus.FORBIDDEN, "PROFILE_REQUIRED", "Complete your doctor profile first.");
                if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                return response.bodyTo(DoctorProfile.class);
            });
            if (doctor == null || doctor.doctorId() == null) throw unavailable();
            return new Actor("DOCTOR", doctor.doctorId());
        } catch (RestClientException ex) { throw unavailable(); }
    }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_UNAVAILABLE", "Doctor profile verification is temporarily unavailable."); }
    public record Actor(String role, UUID id) {}
    record DoctorProfile(UUID doctorId) {}
}
