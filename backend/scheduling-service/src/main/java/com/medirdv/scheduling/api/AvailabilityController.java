package com.medirdv.scheduling.api;

import com.medirdv.scheduling.core.ScheduleException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class AvailabilityController {
    private final JdbcTemplate jdbc;
    private final Clock clock = Clock.systemUTC();
    AvailabilityController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/api/v1/doctors/{doctorId}/slots")
    public List<AvailableSlot> available(@PathVariable String doctorId, @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        UUID id = doctorId(doctorId);
        Instant start = instant(from), end = instant(to);
        if (!start.isBefore(end)) throw invalid();
        return jdbc.query("SELECT s.slot_id, s.start_at, s.end_at, s.status, sc.timezone FROM slots s JOIN schedules sc ON sc.schedule_id = s.schedule_id WHERE s.doctor_id = ? AND s.status = 'FREE' AND s.start_at >= ? AND s.start_at < ? AND s.start_at > ? ORDER BY s.start_at, s.slot_id",
                (rs, row) -> new AvailableSlot(rs.getObject(1, UUID.class), id, rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant(), rs.getString(4), rs.getString(5)),
                id, Timestamp.from(start), Timestamp.from(end), Timestamp.from(clock.instant()));
    }
    public record AvailableSlot(UUID slotId, UUID doctorId, Instant startAt, Instant endAt, String status, String timezone) {}
    private UUID doctorId(String value) {
        try { UUID id = UUID.fromString(value); if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException(); return id; }
        catch (IllegalArgumentException ex) { throw invalid(); }
    }
    private Instant instant(String value) {
        if (value == null) throw invalid();
        try { return Instant.parse(value); }
        catch (DateTimeException ex) { throw invalid(); }
    }
    private ScheduleException invalid() { return new ScheduleException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid doctor or availability range."); }
    @ExceptionHandler(ScheduleException.class)
    ResponseEntity<Map<String, String>> error(ScheduleException ex) { return ResponseEntity.status(ex.status()).body(Map.of("code", ex.code(), "message", ex.getMessage())); }
}
