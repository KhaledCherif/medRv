package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.SlotContext;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BookingService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final BookingEligibility eligibility;
    private final SlotContext slots;
    BookingService(JdbcTemplate jdbc, TransactionTemplate transactions, BookingEligibility eligibility, SlotContext slots) {
        this.jdbc = jdbc; this.transactions = transactions; this.eligibility = eligibility; this.slots = slots;
    }

    public Appointment request(UUID patient, String key, Input input) {
        var existing = find(patient, key, false);
        if (existing == null) {
            Instant expires;
            try {
                if (input.eligibilityCheckId() == null) { slots.validateUninsured(input.doctorId(), input.slotId(), input.slotStartAt()); expires = input.slotStartAt(); }
                else expires = eligibility.verify(patient, input.doctorId(), input.slotId(), input.eligibilityCheckId(), input.proceedDespiteOutcome()).expiresAt();
            }
            catch (AppointmentException ex) {
                if (find(patient, key, false) == null) throw ex;
                expires = null;
            }
            if (expires != null) {
            try {
                jdbc.update("INSERT INTO booking_attempts (patient_id,idempotency_key,appointment_id,doctor_id,slot_id,eligibility_check_id,proceed_despite_outcome,slot_start_at,expires_at,state,created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                        patient, key, UUID.randomUUID(), input.doctorId(), input.slotId(), input.eligibilityCheckId(), input.proceedDespiteOutcome(), input.slotStartAt() == null ? null : Timestamp.from(input.slotStartAt()), Timestamp.from(expires), "PREPARED", Timestamp.from(Instant.now()));
            } catch (DuplicateKeyException ignored) { /* concurrent request; compare the saved attempt below */ }
            }
        }
        Outcome result;
        try { result = transactions.execute(status -> {
            Attempt attempt = find(patient, key, true);
            if (attempt == null) throw unavailable();
            if (!attempt.input().equals(input)) throw new AppointmentException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Idempotency key was already used for a different request.");
            return process(attempt);
        }); } catch (AppointmentException ex) {
            if (ex.status() == HttpStatus.SERVICE_UNAVAILABLE) throw unavailable();
            throw ex;
        } catch (DataAccessException ex) { throw unavailable(); }
        return reply(result);
    }

    private Outcome process(Attempt attempt) {
        if (attempt.state().equals("COMPLETED")) return new Outcome("COMPLETED", appointment(attempt.appointmentId()));
        if (!attempt.state().equals("PREPARED")) return new Outcome(attempt.state(), null);
        boolean expired = !attempt.expiresAt().isAfter(Instant.now());
        var reservation = slots.reserve(attempt.input().slotId(), attempt.appointmentId(), attempt.patientId(), expired);
        if (!reservation.reserved()) { change(attempt, "CONFLICT"); return new Outcome("CONFLICT", null); }
        if (expired) {
            slots.release(attempt.input().slotId(), attempt.appointmentId());
            change(attempt, "EXPIRED"); return new Outcome("EXPIRED", null);
        }
        var now = Instant.now();
        jdbc.update("INSERT INTO appointments (appointment_id,patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,proceed_despite_outcome,requested_at) VALUES (?,?,?,?,?,?,?,?,?)",
                attempt.appointmentId(), attempt.patientId(), attempt.input().doctorId(), attempt.input().slotId(), attempt.input().eligibilityCheckId(), Timestamp.from(reservation.startAt()), "PENDING_CONFIRMATION", attempt.input().proceedDespiteOutcome(), Timestamp.from(now));
        jdbc.update("INSERT INTO appointment_event_outbox (event_id, appointment_id, patient_id, doctor_id, slot_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), attempt.appointmentId(), attempt.patientId(), attempt.input().doctorId(), attempt.input().slotId(), Timestamp.from(now));
        change(attempt, "COMPLETED");
        return new Outcome("COMPLETED", appointment(attempt.appointmentId()));
    }

    @Scheduled(fixedDelayString = "${appointment.booking-recovery-delay-ms:30000}", initialDelayString = "${appointment.booking-recovery-delay-ms:30000}")
    void recover() {
        List<Key> pending = jdbc.query("SELECT patient_id,idempotency_key FROM booking_attempts WHERE state = 'PREPARED' ORDER BY created_at LIMIT 50",
                (rs, row) -> new Key(rs.getObject(1, UUID.class), rs.getString(2)));
        for (var key : pending) {
            try { transactions.executeWithoutResult(status -> { var attempt = find(key.patient(), key.key(), true); if (attempt != null) process(attempt); }); }
            catch (RuntimeException ignored) { /* preserve PREPARED for the next reconciliation */ }
        }
    }

    private void change(Attempt attempt, String state) { jdbc.update("UPDATE booking_attempts SET state = ? WHERE patient_id = ? AND idempotency_key = ?", state, attempt.patientId(), attempt.key()); }
    private Attempt find(UUID patient, String key, boolean lock) {
        return jdbc.query("SELECT appointment_id,doctor_id,slot_id,eligibility_check_id,proceed_despite_outcome,expires_at,state,slot_start_at FROM booking_attempts WHERE patient_id = ? AND idempotency_key = ?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new Attempt(patient, key, rs.getObject(1, UUID.class), new Input(rs.getObject(2, UUID.class), rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), rs.getObject(5, Boolean.class), rs.getTimestamp(8) == null ? null : rs.getTimestamp(8).toInstant()), rs.getTimestamp(6).toInstant(), rs.getString(7)), patient, key).stream().findFirst().orElse(null);
    }
    private Appointment appointment(UUID id) {
        return jdbc.queryForObject("SELECT patient_id,doctor_id,slot_id,eligibility_check_id,start_at,status,proceed_despite_outcome,requested_at FROM appointments WHERE appointment_id = ?",
                (rs, row) -> new Appointment(id, rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), rs.getTimestamp(5).toInstant(), rs.getString(6), rs.getObject(7, Boolean.class), rs.getTimestamp(8).toInstant()), id);
    }
    private Appointment reply(Outcome result) {
        if (result == null) throw unavailable();
        if (result.state().equals("COMPLETED")) return result.appointment();
        throw new AppointmentException(HttpStatus.CONFLICT, result.state().equals("EXPIRED") ? "ELIGIBILITY_INVALID" : "SLOT_UNAVAILABLE", "Booking could not be completed.");
    }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "BOOKING_RECOVERY_PENDING", "Booking is being recovered; retry with the same idempotency key."); }
    public record Input(UUID doctorId, UUID slotId, UUID eligibilityCheckId, Boolean proceedDespiteOutcome, Instant slotStartAt) {}
    public record Appointment(UUID appointmentId, UUID patientId, UUID doctorId, UUID slotId, UUID eligibilityCheckId, Instant startAt, String status, Boolean proceedDespiteOutcome, Instant requestedAt) {}
    private record Attempt(UUID patientId, String key, UUID appointmentId, Input input, Instant expiresAt, String state) {}
    private record Outcome(String state, Appointment appointment) {}
    private record Key(UUID patient, String key) {}
}
