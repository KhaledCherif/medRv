package com.medirdv.scheduling;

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
class AvailabilityController {
    private final JdbcTemplate jdbc;
    private final Clock clock = Clock.systemUTC();
    AvailabilityController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/api/v1/doctors/{doctorId}/slots")
    List<ScheduleService.Slot> available(@PathVariable String doctorId, @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        UUID id = doctorId(doctorId);
        Instant start = instant(from), end = instant(to);
        if (!start.isBefore(end)) throw invalid();
        return jdbc.query("SELECT slot_id, start_at, end_at, status FROM slots WHERE doctor_id = ? AND status = 'FREE' AND start_at >= ? AND start_at < ? AND start_at > ? ORDER BY start_at, slot_id",
                (rs, row) -> new ScheduleService.Slot(rs.getObject(1, UUID.class), id, rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant(), rs.getString(4)),
                id, Timestamp.from(start), Timestamp.from(end), Timestamp.from(clock.instant()));
    }
    String timezone(UUID slotId) {
        return jdbc.queryForObject("SELECT schedules.timezone FROM slots JOIN schedules ON schedules.schedule_id = slots.schedule_id WHERE slots.slot_id = ?", String.class, slotId);
    }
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
    ResponseEntity<Map<String, String>> error(ScheduleException ex) { return ResponseEntity.status(ex.status).body(Map.of("code", ex.code, "message", ex.getMessage())); }
}
