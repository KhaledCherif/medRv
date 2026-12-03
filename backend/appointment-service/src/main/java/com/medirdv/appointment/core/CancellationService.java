package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.SlotContext;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CancellationService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final AppointmentQueries queries;
    private final SlotContext slots;
    private final Clock clock;
    @Autowired CancellationService(JdbcTemplate jdbc, TransactionTemplate transactions, AppointmentQueries queries, SlotContext slots) { this(jdbc, transactions, queries, slots, Clock.systemUTC()); }
    CancellationService(JdbcTemplate jdbc, TransactionTemplate transactions, AppointmentQueries queries, SlotContext slots, Clock clock) {
        this.jdbc = jdbc; this.transactions = transactions; this.queries = queries; this.slots = slots; this.clock = clock;
    }

    public AppointmentQueries.Appointment cancel(AppointmentActor.Actor actor, UUID id, String key, String reason) {
        var appointment = queries.get(actor, id);
        try {
            transactions.executeWithoutResult(tx -> {
                jdbc.queryForObject("SELECT appointment_id FROM appointments WHERE appointment_id = ? FOR UPDATE", UUID.class, id);
                var previous = find(id, false);
                if (previous != null) {
                    if (!previous.role().equals(actor.role()) || !previous.actorId().equals(actor.id()) || !previous.key().equals(key) || !Objects.equals(previous.reason(), reason)) throw conflict();
                    return;
                }
                String state = jdbc.queryForObject("SELECT status FROM appointments WHERE appointment_id = ?", String.class, id);
                if (!"PENDING_CONFIRMATION".equals(state) && !"CONFIRMED".equals(state)) throw conflict();
                Integer pendingDecision = jdbc.queryForObject("SELECT COUNT(*) FROM doctor_decisions WHERE appointment_id = ? AND state = 'PREPARED'", Integer.class, id);
                if (pendingDecision != null && pendingDecision > 0) throw conflict();
                if (actor.role().equals("PATIENT") && !patientMayCancel(appointment.startAt(), clock.instant())) throw conflict();
                jdbc.update("INSERT INTO appointment_cancellations (appointment_id,actor_role,actor_id,idempotency_key,reason,state,created_at) VALUES (?,?,?,?,?,'PREPARED',?)", id, actor.role(), actor.id(), key, reason, Timestamp.from(clock.instant()));
            });
        } catch (DuplicateKeyException ex) { throw conflict(); }
        try { transactions.executeWithoutResult(tx -> process(find(id, true), appointment.slotId())); }
        catch (AppointmentException ex) { if (ex.status() == HttpStatus.SERVICE_UNAVAILABLE) throw unavailable(); throw ex; }
        catch (DataAccessException ex) { throw unavailable(); }
        return queries.get(actor, id);
    }

    static boolean patientMayCancel(Instant start, Instant now) { return !start.isBefore(now.plusSeconds(24 * 60 * 60)); }

    private void process(Cancellation cancellation, UUID slot) {
        if (cancellation == null) throw unavailable();
        if (cancellation.state().equals("COMPLETED")) return;
        slots.cancel(slot, cancellation.appointmentId());
        String status = cancellation.role().equals("PATIENT") ? "CANCELLED_BY_PATIENT" : "CANCELLED_BY_DOCTOR";
        int updated = jdbc.update("UPDATE appointments SET status = ?, cancelled_at = ?, cancellation_reason = ? WHERE appointment_id = ? AND status IN ('PENDING_CONFIRMATION','CONFIRMED')", status, Timestamp.from(clock.instant()), cancellation.reason(), cancellation.appointmentId());
        if (updated != 1) throw unavailable();
        AppointmentEvents.record(jdbc, cancellation.appointmentId(), "CANCELLED", status, cancellation.role(), clock.instant());
        jdbc.update("UPDATE appointment_cancellations SET state = 'COMPLETED' WHERE appointment_id = ?", cancellation.appointmentId());
    }
    @Scheduled(fixedDelayString = "${appointment.booking-recovery-delay-ms:30000}", initialDelayString = "${appointment.booking-recovery-delay-ms:30000}")
    void recover() {
        List<UUID> ids = jdbc.query("SELECT appointment_id FROM appointment_cancellations WHERE state = 'PREPARED' ORDER BY created_at LIMIT 50", (rs, row) -> rs.getObject(1, UUID.class));
        for (var id : ids) {
            try { transactions.executeWithoutResult(tx -> {
                var cancellation = find(id, true);
                if (cancellation != null) process(cancellation, jdbc.queryForObject("SELECT slot_id FROM appointments WHERE appointment_id = ?", UUID.class, id));
            }); } catch (RuntimeException ignored) { /* retain attempt for recovery */ }
        }
    }
    private Cancellation find(UUID id, boolean lock) {
        return jdbc.query("SELECT actor_role,actor_id,idempotency_key,reason,state FROM appointment_cancellations WHERE appointment_id = ?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new Cancellation(id, rs.getString(1), rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4), rs.getString(5)), id).stream().findFirst().orElse(null);
    }
    private static AppointmentException conflict() { return new AppointmentException(HttpStatus.CONFLICT, "CANCELLATION_CONFLICT", "Cancellation is not allowed or conflicts with another request."); }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "CANCELLATION_RECOVERY_PENDING", "Cancellation is being recovered; retry with the same idempotency key."); }
    private record Cancellation(UUID appointmentId, String role, UUID actorId, String key, String reason, String state) {}
}
