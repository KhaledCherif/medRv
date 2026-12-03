package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.SlotContext;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "appointment.booking-recovery-delay-ms=3600000")
class CancellationServiceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired AppointmentQueries queries;
    @Autowired DoctorDecisionService decisions;
    @MockBean SlotContext slots;
    final Instant now = Instant.parse("2030-01-01T00:00:00Z");
    CancellationService service;
    UUID id, patient, doctor, slot;

    @BeforeEach void setup() {
        id = UUID.randomUUID(); patient = UUID.randomUUID(); doctor = UUID.randomUUID(); slot = UUID.randomUUID();
        service = new CancellationService(jdbc, tx, queries, slots, Clock.fixed(now, ZoneOffset.UTC));
        jdbc.update("INSERT INTO appointments (appointment_id,patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,requested_at) VALUES (?,?,?,?,?,?,?,?)", id, patient, doctor, slot, UUID.randomUUID(), Timestamp.from(now.plusSeconds(86400)), "PENDING_CONFIRMATION", Timestamp.from(now));
    }
    @AfterEach void cleanup() { jdbc.update("DELETE FROM appointment_cancellations WHERE appointment_id = ?", id); jdbc.update("DELETE FROM doctor_decisions WHERE appointment_id = ?", id); jdbc.update("DELETE FROM appointments WHERE appointment_id = ?", id); }
    @Test void exactBoundaryAndDoctorException() {
        assertThat(CancellationService.patientMayCancel(now.plusSeconds(86400), now)).isTrue();
        assertThat(CancellationService.patientMayCancel(now.plusSeconds(86399), now)).isFalse();
        jdbc.update("UPDATE appointments SET start_at = ? WHERE appointment_id = ?", Timestamp.from(now.plusSeconds(86399)), id);
        assertFailure(() -> service.cancel(new AppointmentActor.Actor("PATIENT", patient), id, "patient", null), HttpStatus.CONFLICT);
        var result = service.cancel(new AppointmentActor.Actor("DOCTOR", doctor), id, "doctor", "Reason");
        assertThat(result.status()).isEqualTo("CANCELLED_BY_DOCTOR");
        assertThat(jdbc.queryForObject("SELECT cancelled_by FROM appointment_event_outbox WHERE appointment_id = ? AND event_type = 'CANCELLED'", String.class, id)).isEqualTo("DOCTOR");
        assertThat(result.cancellationReason()).isEqualTo("Reason");
    }
    @Test void retryRecoversAndRejectsDifferentActorOrPayload() {
        var actor = new AppointmentActor.Actor("PATIENT", patient);
        doThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Unavailable"))
                .doNothing().when(slots).cancel(slot, id);
        assertFailure(() -> service.cancel(actor, id, "key", null), HttpStatus.SERVICE_UNAVAILABLE);
        assertFailure(() -> decisions.decide(new AppointmentActor.Actor("DOCTOR", doctor), id, "decision", "CONFIRM", null), HttpStatus.CONFLICT);
        assertThat(service.cancel(actor, id, "key", null).status()).isEqualTo("CANCELLED_BY_PATIENT");
        assertThat(service.cancel(actor, id, "key", null).status()).isEqualTo("CANCELLED_BY_PATIENT");
        assertThat(jdbc.queryForObject("SELECT cancelled_by FROM appointment_event_outbox WHERE appointment_id = ? AND event_type = 'CANCELLED'", String.class, id)).isEqualTo("PATIENT");
        verify(slots, times(2)).cancel(slot, id);
        assertFailure(() -> service.cancel(actor, id, "other", null), HttpStatus.CONFLICT);
        assertFailure(() -> service.cancel(new AppointmentActor.Actor("PATIENT", UUID.randomUUID()), id, "x", null), HttpStatus.FORBIDDEN);
    }
    @Test void pendingDoctorDecisionBlocksCancellation() {
        doThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Unavailable")).when(slots).decide(slot, id, "CONFIRM");
        assertFailure(() -> decisions.decide(new AppointmentActor.Actor("DOCTOR", doctor), id, "decision", "CONFIRM", null), HttpStatus.SERVICE_UNAVAILABLE);
        assertFailure(() -> service.cancel(new AppointmentActor.Actor("PATIENT", patient), id, "cancel", null), HttpStatus.CONFLICT);
        verify(slots, never()).cancel(slot, id);
    }
    @Test void competingCancellationAndDecisionCannotBothChangeSlot() throws Exception {
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var cancel = pool.submit(() -> { start.await(); try { service.cancel(new AppointmentActor.Actor("PATIENT", patient), id, "cancel", null); return "SUCCESS"; } catch (AppointmentException ex) { if (ex.status() == HttpStatus.CONFLICT) return "CONFLICT"; throw ex; } });
            var confirm = pool.submit(() -> { start.await(); try { decisions.decide(new AppointmentActor.Actor("DOCTOR", doctor), id, "confirm", "CONFIRM", null); return "SUCCESS"; } catch (AppointmentException ex) { if (ex.status() == HttpStatus.CONFLICT) return "CONFLICT"; throw ex; } });
            start.countDown();
            var outcomes = java.util.List.of(cancel.get(10, java.util.concurrent.TimeUnit.SECONDS), confirm.get(10, java.util.concurrent.TimeUnit.SECONDS));
            // If confirmation commits first, subsequent cancellation is a valid transition.
            if (outcomes.stream().filter("SUCCESS"::equals).count() == 2) {
                verify(slots).decide(slot, id, "CONFIRM"); verify(slots).cancel(slot, id);
                assertThat(queries.get(new AppointmentActor.Actor("PATIENT", patient), id).status()).isEqualTo("CANCELLED_BY_PATIENT");
            } else assertThat(outcomes).containsExactlyInAnyOrder("SUCCESS", "CONFLICT");
        } finally { pool.shutdownNow(); }
    }
    private void assertFailure(Runnable action, HttpStatus expected) { assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(expected)); }
}
