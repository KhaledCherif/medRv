package com.medirdv.appointment.core;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AppointmentQueries {
    private static final Set<String> STATUSES = Set.of("PENDING_CONFIRMATION", "CONFIRMED", "DECLINED", "CANCELLED_BY_PATIENT", "CANCELLED_BY_DOCTOR", "COMPLETED");
    private final JdbcTemplate jdbc;
    AppointmentQueries(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Page list(AppointmentActor.Actor actor, String status, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (status != null && !STATUSES.contains(status))) throw invalid();
        String owner = actor.role().equals("PATIENT") ? "patient_id" : "doctor_id";
        String where = " WHERE " + owner + " = ?" + (status == null ? "" : " AND status = ?");
        Object[] params = status == null ? new Object[] {actor.id()} : new Object[] {actor.id(), status};
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM appointments" + where, Long.class, params);
        Object[] paged = status == null ? new Object[] {actor.id(), size, (long) page * size} : new Object[] {actor.id(), status, size, (long) page * size};
        var items = jdbc.query("SELECT * FROM appointments" + where + " ORDER BY start_at DESC, appointment_id LIMIT ? OFFSET ?", (rs, row) -> map(rs), paged);
        return new Page(items, page, size, total);
    }

    public Appointment get(AppointmentActor.Actor actor, UUID id) {
        var result = jdbc.query("SELECT * FROM appointments WHERE appointment_id = ?", (rs, row) -> map(rs), id);
        if (result.isEmpty()) throw new AppointmentException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Appointment not found.");
        var appointment = result.get(0);
        boolean owner = actor.role().equals("PATIENT") ? appointment.patientId().equals(actor.id()) : appointment.doctorId().equals(actor.id());
        if (!owner) throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Appointment access denied.");
        return appointment;
    }
    private static Instant time(ResultSet rs, String column) throws SQLException { var value = rs.getTimestamp(column); return value == null ? null : value.toInstant(); }
    private static Appointment map(ResultSet rs) throws SQLException {
        return new Appointment(rs.getObject("appointment_id", UUID.class), rs.getObject("patient_id", UUID.class), rs.getObject("doctor_id", UUID.class), rs.getObject("slot_id", UUID.class),
                rs.getObject("eligibility_check_id", UUID.class), time(rs, "start_at"), rs.getString("status"), rs.getObject("proceed_despite_outcome", Boolean.class), time(rs, "requested_at"),
                time(rs, "confirmed_at"), time(rs, "completed_at"), time(rs, "cancelled_at"), rs.getString("cancellation_reason"));
    }
    private AppointmentException invalid() { return new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid appointment filter or pagination."); }
    public record Appointment(UUID appointmentId, UUID patientId, UUID doctorId, UUID slotId, UUID eligibilityCheckId, Instant startAt, String status, Boolean proceedDespiteOutcome, Instant requestedAt, Instant confirmedAt, Instant completedAt, Instant cancelledAt, String cancellationReason) {}
    public record Page(List<Appointment> items, int page, int size, long totalItems) {}
}
