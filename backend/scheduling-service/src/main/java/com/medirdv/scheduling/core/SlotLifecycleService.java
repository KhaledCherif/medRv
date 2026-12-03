package com.medirdv.scheduling.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SlotLifecycleService {
    private final JdbcTemplate jdbc;
    SlotLifecycleService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public Result apply(String operation, UUID slotId, UUID appointmentId, UUID patientId, String reason, String key) {
        String hash = hash(operation + "|" + slotId + "|" + appointmentId + "|" + patientId + "|" + reason);
        jdbc.update("INSERT INTO slot_operation_locks (operation, idempotency_key) VALUES (?, ?) ON CONFLICT DO NOTHING", operation, key);
        jdbc.queryForObject("SELECT idempotency_key FROM slot_operation_locks WHERE operation = ? AND idempotency_key = ? FOR UPDATE", String.class, operation, key);
        List<Stored> previous = jdbc.query("SELECT request_hash, result, current_status, start_at FROM slot_operations WHERE operation = ? AND idempotency_key = ?",
                (rs, row) -> new Stored(rs.getString(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toInstant()), operation, key);
        if (!previous.isEmpty()) {
            Stored stored = previous.get(0);
            if (!stored.hash().equals(hash)) return new Result("IDEMPOTENCY_CONFLICT", null, null);
            var current = jdbc.query("SELECT status FROM slots WHERE slot_id = ?", (rs, row) -> rs.getString(1), slotId);
            return new Result(stored.result().equals("OK") ? "ALREADY_APPLIED" : stored.result(), current.isEmpty() ? null : current.get(0), stored.start());
        }
        jdbc.update("INSERT INTO slot_appointment_locks (appointment_id) VALUES (?) ON CONFLICT DO NOTHING", appointmentId);
        jdbc.queryForObject("SELECT appointment_id FROM slot_appointment_locks WHERE appointment_id = ? FOR UPDATE", UUID.class, appointmentId);
        var doctors = jdbc.query("SELECT doctor_id FROM slots WHERE slot_id = ?", (rs, row) -> rs.getObject(1, UUID.class), slotId);
        Result result;
        if (doctors.isEmpty()) result = new Result("NOT_FOUND", null, null);
        else {
            UUID doctorId = doctors.get(0);
            jdbc.update("INSERT INTO schedule_doctor_locks (doctor_id) VALUES (?) ON CONFLICT DO NOTHING", doctorId);
            jdbc.queryForObject("SELECT doctor_id FROM schedule_doctor_locks WHERE doctor_id = ? FOR UPDATE", UUID.class, doctorId);
            var slots = jdbc.query("SELECT status, appointment_id, patient_id, start_at FROM slots WHERE slot_id = ? FOR UPDATE",
                    (rs, row) -> new Current(rs.getString(1), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class), rs.getTimestamp(4).toInstant()), slotId);
            result = slots.isEmpty() ? new Result("NOT_FOUND", null, null) : transition(operation, slotId, appointmentId, patientId, slots.get(0));
        }
        jdbc.update("INSERT INTO slot_operations (operation, idempotency_key, request_hash, result, slot_id, appointment_id, current_status, start_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", operation, key, hash, result.code(), slotId, appointmentId, result.status(), result.start() == null ? null : Timestamp.from(result.start()));
        return result;
    }

    private Result transition(String operation, UUID slotId, UUID appointmentId, UUID patientId, Current slot) {
        if (operation.equals("RESERVE")) {
            if (slot.status().equals("FREE")) {
                if (!slot.start().isAfter(Instant.now())) return new Result("SLOT_UNAVAILABLE", slot.status(), null);
                Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE appointment_id = ? AND slot_id <> ?", Integer.class, appointmentId, slotId);
                if (existing != null && existing > 0) return new Result("INVALID_STATE", slot.status(), null);
                jdbc.update("UPDATE slots SET status = 'PENDING', appointment_id = ?, patient_id = ? WHERE slot_id = ?", appointmentId, patientId, slotId);
                return new Result("OK", "PENDING", slot.start());
            }
            if (appointmentId.equals(slot.appointment()) && patientId.equals(slot.patient())) return new Result("ALREADY_APPLIED", slot.status(), slot.start());
            return new Result("SLOT_UNAVAILABLE", slot.status(), null);
        }
        if (!appointmentId.equals(slot.appointment())) return new Result("INVALID_STATE", slot.status(), null);
        if (operation.equals("CONFIRM")) {
            if (slot.status().equals("BOOKED")) return new Result("ALREADY_APPLIED", "BOOKED", null);
            if (!slot.status().equals("PENDING")) return new Result("INVALID_STATE", slot.status(), null);
            jdbc.update("UPDATE slots SET status = 'BOOKED' WHERE slot_id = ?", slotId);
            return new Result("OK", "BOOKED", null);
        }
        if (!slot.status().equals("PENDING") && !slot.status().equals("BOOKED")) return new Result("INVALID_STATE", slot.status(), null);
        jdbc.update("UPDATE slots SET status = 'FREE', appointment_id = NULL, patient_id = NULL WHERE slot_id = ?", slotId);
        return new Result("OK", "FREE", null);
    }
    private String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    record Current(String status, UUID appointment, UUID patient, Instant start) {}
    record Stored(String hash, String result, String status, Instant start) {}
    public record Result(String code, String status, Instant start) {}
}
