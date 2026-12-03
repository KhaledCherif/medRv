package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.SlotContext;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DoctorDecisionService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final AppointmentQueries queries;
    private final SlotContext slots;
    DoctorDecisionService(JdbcTemplate jdbc, TransactionTemplate transactions, AppointmentQueries queries, SlotContext slots) {
        this.jdbc = jdbc; this.transactions = transactions; this.queries = queries; this.slots = slots;
    }

    public AppointmentQueries.Appointment decide(AppointmentActor.Actor actor, UUID id, String key, String action, String reason) {
        if (!actor.role().equals("DOCTOR")) throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctor role required.");
        var appointment = queries.get(actor, id);
        try {
            transactions.executeWithoutResult(tx -> {
                jdbc.queryForObject("SELECT appointment_id FROM appointments WHERE appointment_id = ? FOR UPDATE", UUID.class, id);
                var previous = find(id, false);
                if (previous == null) {
                    Integer cancellation = jdbc.queryForObject("SELECT COUNT(*) FROM appointment_cancellations WHERE appointment_id = ?", Integer.class, id);
                    if (cancellation != null && cancellation > 0) throw conflict();
                    String status = jdbc.queryForObject("SELECT status FROM appointments WHERE appointment_id = ?", String.class, id);
                    if (!"PENDING_CONFIRMATION".equals(status)) throw conflict();
                    jdbc.update("INSERT INTO doctor_decisions (appointment_id,doctor_id,idempotency_key,action,reason,state,created_at) VALUES (?,?,?,?,?,'PREPARED',?)", id, actor.id(), key, action, reason, Timestamp.from(Instant.now()));
                } else if (!previous.doctorId().equals(actor.id()) || !previous.key().equals(key) || !previous.action().equals(action) || !Objects.equals(previous.reason(), reason)) throw conflict();
            });
        } catch (DuplicateKeyException ex) { throw conflict(); }
        try {
            transactions.executeWithoutResult(tx -> process(find(id, true), appointment.slotId()));
        } catch (AppointmentException ex) {
            if (ex.status() == HttpStatus.SERVICE_UNAVAILABLE) throw unavailable();
            throw ex;
        } catch (DataAccessException ex) { throw unavailable(); }
        return queries.get(actor, id);
    }

    private void process(Decision decision, UUID slot) {
        if (decision == null) throw unavailable();
        if (decision.state().equals("COMPLETED")) return;
        slots.decide(slot, decision.appointmentId(), decision.action());
        String status = decision.action().equals("CONFIRM") ? "CONFIRMED" : "DECLINED";
        int updated = decision.action().equals("CONFIRM")
                ? jdbc.update("UPDATE appointments SET status = ?, confirmed_at = ? WHERE appointment_id = ? AND status = 'PENDING_CONFIRMATION'", status, Timestamp.from(Instant.now()), decision.appointmentId())
                : jdbc.update("UPDATE appointments SET status = ? WHERE appointment_id = ? AND status = 'PENDING_CONFIRMATION'", status, decision.appointmentId());
        if (updated != 1) throw unavailable();
        AppointmentEvents.record(jdbc, decision.appointmentId(), status, status, null, Instant.now());
        jdbc.update("UPDATE doctor_decisions SET state = 'COMPLETED' WHERE appointment_id = ?", decision.appointmentId());
    }

    @Scheduled(fixedDelayString = "${appointment.booking-recovery-delay-ms:30000}", initialDelayString = "${appointment.booking-recovery-delay-ms:30000}")
    void recover() {
        List<UUID> ids = jdbc.query("SELECT appointment_id FROM doctor_decisions WHERE state = 'PREPARED' ORDER BY created_at LIMIT 50", (rs, row) -> rs.getObject(1, UUID.class));
        for (var id : ids) {
            try { transactions.executeWithoutResult(tx -> {
                var decision = find(id, true);
                if (decision != null) {
                    UUID slot = jdbc.queryForObject("SELECT slot_id FROM appointments WHERE appointment_id = ?", UUID.class, id);
                    process(decision, slot);
                }
            }); } catch (RuntimeException ignored) { /* retain attempt for recovery */ }
        }
    }
    private Decision find(UUID id, boolean lock) {
        return jdbc.query("SELECT doctor_id,idempotency_key,action,reason,state FROM doctor_decisions WHERE appointment_id = ?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new Decision(id, rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), id).stream().findFirst().orElse(null);
    }
    private static AppointmentException conflict() { return new AppointmentException(HttpStatus.CONFLICT, "DECISION_CONFLICT", "Appointment decision conflicts with its current state or a previous request."); }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "DECISION_RECOVERY_PENDING", "Decision is being recovered; retry with the same idempotency key."); }
    private record Decision(UUID appointmentId, UUID doctorId, String key, String action, String reason, String state) {}
}
