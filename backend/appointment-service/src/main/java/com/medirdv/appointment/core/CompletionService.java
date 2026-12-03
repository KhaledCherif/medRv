package com.medirdv.appointment.core;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CompletionService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final AppointmentQueries queries;
    CompletionService(JdbcTemplate jdbc, TransactionTemplate transactions, AppointmentQueries queries) { this.jdbc = jdbc; this.transactions = transactions; this.queries = queries; }

    public AppointmentQueries.Appointment complete(AppointmentActor.Actor actor, UUID id, String key) {
        queries.get(actor, id);
        if (!actor.role().equals("DOCTOR")) throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctor role required.");
        try {
            transactions.executeWithoutResult(tx -> {
                jdbc.queryForObject("SELECT appointment_id FROM appointments WHERE appointment_id = ? FOR UPDATE", UUID.class, id);
                var previous = jdbc.query("SELECT doctor_id,idempotency_key FROM appointment_completions WHERE appointment_id = ?", (rs, row) -> new Previous(rs.getObject(1, UUID.class), rs.getString(2)), id);
                if (!previous.isEmpty()) {
                    if (!previous.get(0).doctor().equals(actor.id()) || !previous.get(0).key().equals(key)) throw conflict();
                    return;
                }
                var current = queries.get(actor, id);
                CompletionPolicy.requireAllowed(actor, current, Instant.now());
                Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM appointment_cancellations WHERE appointment_id = ? AND state = 'PREPARED'", Integer.class, id);
                if (pending != null && pending > 0) throw conflict();
                Instant now = Instant.now();
                jdbc.update("INSERT INTO appointment_completions (appointment_id,doctor_id,idempotency_key,created_at) VALUES (?,?,?,?)", id, actor.id(), key, Timestamp.from(now));
                jdbc.update("UPDATE appointments SET status = 'COMPLETED', completed_at = ? WHERE appointment_id = ?", Timestamp.from(now), id);
                AppointmentEvents.record(jdbc, id, "COMPLETED", "COMPLETED", null, now);
            });
        } catch (DuplicateKeyException ex) { throw conflict(); }
        return queries.get(actor, id);
    }
    private static AppointmentException conflict() { return new AppointmentException(HttpStatus.CONFLICT, "COMPLETION_CONFLICT", "Completion conflicts with an existing request or cancellation."); }
    private record Previous(UUID doctor, String key) {}
}
