package com.medirdv.appointment.core;

import static org.assertj.core.api.Assertions.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "appointment.booking-recovery-delay-ms=3600000")
class AppointmentQueriesTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired AppointmentQueries queries;
    UUID patient, doctor, first;

    @BeforeEach void setup() {
        jdbc.update("DELETE FROM booking_attempts"); jdbc.update("DELETE FROM appointments");
        patient = UUID.randomUUID(); doctor = UUID.randomUUID(); first = UUID.randomUUID();
        insert(first, patient, doctor, "PENDING_CONFIRMATION");
        insert(UUID.randomUUID(), patient, doctor, "CONFIRMED");
        insert(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "CONFIRMED");
    }
    @Test void listsOnlyOwnersAndPaginatesWithStatusFilter() {
        var patientActor = new AppointmentActor.Actor("PATIENT", patient);
        var doctorActor = new AppointmentActor.Actor("DOCTOR", doctor);
        assertThat(queries.list(patientActor, null, 0, 1).totalItems()).isEqualTo(2);
        assertThat(queries.list(patientActor, null, 0, 1).items()).hasSize(1);
        assertThat(queries.list(doctorActor, "CONFIRMED", 0, 20).items()).singleElement().extracting(AppointmentQueries.Appointment::status).isEqualTo("CONFIRMED");
        assertThat(queries.list(patientActor, null, 5, 20).items()).isEmpty();
        assertFailure(() -> queries.list(patientActor, "OTHER", 0, 20), HttpStatus.BAD_REQUEST);
        assertFailure(() -> queries.list(patientActor, null, 0, 101), HttpStatus.BAD_REQUEST);
    }
    @Test void permitsParticipantsAndDeniesOtherUsers() {
        assertThat(queries.get(new AppointmentActor.Actor("PATIENT", patient), first).doctorId()).isEqualTo(doctor);
        assertThat(queries.get(new AppointmentActor.Actor("DOCTOR", doctor), first).patientId()).isEqualTo(patient);
        assertFailure(() -> queries.get(new AppointmentActor.Actor("PATIENT", UUID.randomUUID()), first), HttpStatus.FORBIDDEN);
        assertFailure(() -> queries.get(new AppointmentActor.Actor("DOCTOR", UUID.randomUUID()), first), HttpStatus.FORBIDDEN);
        assertFailure(() -> queries.get(new AppointmentActor.Actor("PATIENT", patient), UUID.randomUUID()), HttpStatus.NOT_FOUND);
    }
    private void insert(UUID id, UUID patientId, UUID doctorId, String status) {
        jdbc.update("INSERT INTO appointments (appointment_id,patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,requested_at) VALUES (?,?,?,?,?,?,?,?)",
                id, patientId, doctorId, UUID.randomUUID(), UUID.randomUUID(), Timestamp.from(Instant.now().plusSeconds(3600)), status, Timestamp.from(Instant.now()));
    }
    private void assertFailure(Runnable action, HttpStatus expected) { assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(expected)); }
}
