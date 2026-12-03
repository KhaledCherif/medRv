package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.SlotContext;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "appointment.booking-recovery-delay-ms=3600000")
class DoctorDecisionServiceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired DoctorDecisionService decisions;
    @MockBean SlotContext slots;
    UUID id, doctor, slot;
    AppointmentActor.Actor actor;

    @BeforeEach void setup() {
        id = UUID.randomUUID(); doctor = UUID.randomUUID(); slot = UUID.randomUUID(); actor = new AppointmentActor.Actor("DOCTOR", doctor);
        jdbc.update("INSERT INTO appointments (appointment_id,patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,requested_at) VALUES (?,?,?,?,?,?,?,?)",
                id, UUID.randomUUID(), doctor, slot, UUID.randomUUID(), Timestamp.from(Instant.now().plusSeconds(3600)), "PENDING_CONFIRMATION", Timestamp.from(Instant.now()));
    }
    @AfterEach void cleanup() { jdbc.update("DELETE FROM doctor_decisions WHERE appointment_id = ?", id); jdbc.update("DELETE FROM appointments WHERE appointment_id = ?", id); }

    @Test void confirmsOnceAndRejectsConflictingDecisions() {
        assertThat(decisions.decide(actor, id, "confirm-key", "CONFIRM", null).status()).isEqualTo("CONFIRMED");
        assertThat(decisions.decide(actor, id, "confirm-key", "CONFIRM", null).status()).isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointment_event_outbox WHERE appointment_id = ? AND event_type = 'CONFIRMED'", Integer.class, id)).isEqualTo(1);
        verify(slots, times(1)).decide(slot, id, "CONFIRM");
        assertFailure(() -> decisions.decide(actor, id, "decline-key", "DECLINE", null), HttpStatus.CONFLICT);
        assertFailure(() -> decisions.decide(new AppointmentActor.Actor("DOCTOR", UUID.randomUUID()), id, "other", "CONFIRM", null), HttpStatus.FORBIDDEN);
        assertFailure(() -> decisions.decide(new AppointmentActor.Actor("PATIENT", UUID.randomUUID()), id, "other", "CONFIRM", null), HttpStatus.FORBIDDEN);
    }
    @Test void recoversDeclineAfterSchedulingFailure() {
        doThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Unavailable"))
                .doNothing().when(slots).decide(slot, id, "DECLINE");
        assertFailure(() -> decisions.decide(actor, id, "decline-key", "DECLINE", "Unavailable"), HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(jdbc.queryForObject("SELECT state FROM doctor_decisions WHERE appointment_id = ?", String.class, id)).isEqualTo("PREPARED");
        assertThat(decisions.decide(actor, id, "decline-key", "DECLINE", "Unavailable").status()).isEqualTo("DECLINED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointment_event_outbox WHERE appointment_id = ? AND event_type = 'DECLINED'", Integer.class, id)).isEqualTo(1);
        assertFailure(() -> decisions.decide(actor, id, "decline-key", "DECLINE", "different"), HttpStatus.CONFLICT);
    }
    @Test void concurrentOppositeDecisionsChooseOnlyOne() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            var confirm = pool.submit(() -> decideAfter(start, "confirm-key", "CONFIRM"));
            var decline = pool.submit(() -> decideAfter(start, "decline-key", "DECLINE"));
            start.countDown();
            var results = java.util.List.of(confirm.get(10, java.util.concurrent.TimeUnit.SECONDS), decline.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertThat(results).containsExactlyInAnyOrder("SUCCESS", "CONFLICT");
            verify(slots, times(1)).decide(eq(slot), eq(id), anyString());
        } finally { pool.shutdownNow(); }
    }
    private String decideAfter(java.util.concurrent.CountDownLatch start, String key, String action) throws InterruptedException {
        start.await();
        try { decisions.decide(actor, id, key, action, null); return "SUCCESS"; }
        catch (AppointmentException ex) { if (ex.status() == HttpStatus.CONFLICT) return "CONFLICT"; throw ex; }
    }
    private void assertFailure(Runnable action, HttpStatus expected) { assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(expected)); }
}
