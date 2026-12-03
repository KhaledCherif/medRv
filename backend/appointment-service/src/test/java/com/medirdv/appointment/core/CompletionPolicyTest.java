package com.medirdv.appointment.core;

import static org.assertj.core.api.Assertions.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CompletionPolicyTest {
    @Test void requiresAssignedDoctorConfirmedStateAndStartTime() {
        UUID doctor = UUID.randomUUID(); Instant start = Instant.parse("2030-01-01T10:00:00Z");
        var actor = new AppointmentActor.Actor("DOCTOR", doctor);
        var confirmed = appointment(doctor, start, "CONFIRMED");
        CompletionPolicy.requireAllowed(actor, confirmed, start);
        CompletionPolicy.requireAllowed(actor, confirmed, start.plusSeconds(1));
        failure(() -> CompletionPolicy.requireAllowed(actor, confirmed, start.minusSeconds(1)), HttpStatus.CONFLICT);
        failure(() -> CompletionPolicy.requireAllowed(actor, appointment(doctor, start, "PENDING_CONFIRMATION"), start), HttpStatus.CONFLICT);
        failure(() -> CompletionPolicy.requireAllowed(new AppointmentActor.Actor("DOCTOR", UUID.randomUUID()), confirmed, start), HttpStatus.FORBIDDEN);
        failure(() -> CompletionPolicy.requireAllowed(new AppointmentActor.Actor("PATIENT", UUID.randomUUID()), confirmed, start), HttpStatus.FORBIDDEN);
    }
    private AppointmentQueries.Appointment appointment(UUID doctor, Instant start, String status) {
        return new AppointmentQueries.Appointment(UUID.randomUUID(), UUID.randomUUID(), doctor, UUID.randomUUID(), UUID.randomUUID(), start, status, null, start.minusSeconds(3600), null, null, null, null);
    }
    private void failure(Runnable action, HttpStatus status) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(status));
    }
}
