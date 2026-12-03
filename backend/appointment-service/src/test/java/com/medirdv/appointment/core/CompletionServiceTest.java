package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.DeclarationClient;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
class CompletionServiceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired CompletionService completions;
    @Autowired DeclarationWorkflow workflow;
    @MockBean InsuranceEligibilityClient eligibility;
    @MockBean DeclarationClient declarations;
    UUID id, doctor, patient, slot, check;
    AppointmentActor.Actor actor;

    @BeforeEach void setup() {
        id = UUID.randomUUID(); doctor = UUID.randomUUID(); patient = UUID.randomUUID(); slot = UUID.randomUUID(); check = UUID.randomUUID(); actor = new AppointmentActor.Actor("DOCTOR", doctor);
        jdbc.update("INSERT INTO appointments (appointment_id,patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,requested_at) VALUES (?,?,?,?,?,?,?,?)", id, patient, doctor, slot, check, Timestamp.from(Instant.now().minusSeconds(60)), "CONFIRMED", Timestamp.from(Instant.now().minusSeconds(3600)));
    }
    @AfterEach void cleanup() { jdbc.update("DELETE FROM appointment_completions WHERE appointment_id = ?", id); jdbc.update("DELETE FROM appointments WHERE appointment_id = ?", id); }

    @Test void completionPersistsAndDeclarationRecoversAfterOutage() {
        var result = completions.complete(actor, id, "complete-key");
        assertThat(result.status()).isEqualTo("COMPLETED"); assertThat(result.completedAt()).isNotNull();
        assertThat(completions.complete(actor, id, "complete-key").completedAt()).isEqualTo(result.completedAt());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointment_event_outbox WHERE appointment_id = ? AND event_type = 'COMPLETED'", Integer.class, id)).isEqualTo(1);
        failure(() -> completions.complete(actor, id, "different-key"), HttpStatus.CONFLICT);
        failure(() -> workflow.status(actor, id), HttpStatus.NOT_FOUND);
        var saved = new InsuranceEligibilityClient.SavedCheck(check, doctor, slot, "COVERED", Instant.now(), false, Instant.now().minusSeconds(1), null, "consultation", LocalDate.now());
        when(eligibility.read(patient, check)).thenReturn(saved);
        var declaration = UUID.randomUUID();
        when(declarations.submit(id, patient, saved)).thenThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "DECLARATION_UNAVAILABLE", "Unavailable")).thenReturn(declaration);
        workflow.submitPending();
        assertThat(jdbc.queryForObject("SELECT declaration_id FROM appointment_completions WHERE appointment_id = ?", UUID.class, id)).isNull();
        workflow.submitPending();
        assertThat(jdbc.queryForObject("SELECT declaration_id FROM appointment_completions WHERE appointment_id = ?", UUID.class, id)).isEqualTo(declaration);
        var status = new DeclarationClient.Status(id, "ACCEPTED", Instant.now());
        when(declarations.status(id, declaration, actor)).thenReturn(status);
        assertThat(workflow.status(actor, id)).isEqualTo(status);
        failure(() -> workflow.status(new AppointmentActor.Actor("PATIENT", UUID.randomUUID()), id), HttpStatus.FORBIDDEN);
    }
    @Test void rejectsEarlyAndUnauthorizedCompletionAndPendingCancellation() {
        jdbc.update("UPDATE appointments SET start_at = ? WHERE appointment_id = ?", Timestamp.from(Instant.now().plusSeconds(3600)), id);
        failure(() -> completions.complete(actor, id, "early"), HttpStatus.CONFLICT);
        failure(() -> completions.complete(new AppointmentActor.Actor("DOCTOR", UUID.randomUUID()), id, "other"), HttpStatus.FORBIDDEN);
        jdbc.update("UPDATE appointments SET start_at = ? WHERE appointment_id = ?", Timestamp.from(Instant.now().minusSeconds(1)), id);
        jdbc.update("INSERT INTO appointment_cancellations (appointment_id,actor_role,actor_id,idempotency_key,state,created_at) VALUES (?,'PATIENT',?,?,'PREPARED',?)", id, patient, "cancel-key", Timestamp.from(Instant.now()));
        try { failure(() -> completions.complete(actor, id, "blocked"), HttpStatus.CONFLICT); }
        finally { jdbc.update("DELETE FROM appointment_cancellations WHERE appointment_id = ?", id); }
    }
    @Test void uninsuredCompletionDoesNotSendOrRetryADeclaration() {
        jdbc.update("UPDATE appointments SET eligibility_check_id = NULL WHERE appointment_id = ?", id);
        assertThat(completions.complete(actor, id, "uninsured-complete").status()).isEqualTo("COMPLETED");
        workflow.submitPending();
        verifyNoInteractions(eligibility, declarations);
        failure(() -> workflow.status(actor, id), HttpStatus.NOT_FOUND);
    }
    private void failure(Runnable action, HttpStatus status) { assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(status)); }
}
