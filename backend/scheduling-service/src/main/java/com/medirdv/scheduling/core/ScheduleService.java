package com.medirdv.scheduling.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleService {
    private final JdbcTemplate jdbc;
    ScheduleService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public Schedule create(UUID doctorId, JsonNode body) {
        Input input = validate(body);
        lockDoctor(doctorId);
        requireFuture(input.slots());
        checkOverlaps(doctorId, null, input.slots());
        UUID scheduleId = UUID.randomUUID();
        jdbc.update("INSERT INTO schedules (schedule_id, doctor_id, timezone) VALUES (?, ?, ?)", scheduleId, doctorId, input.timezone());
        return new Schedule(scheduleId, doctorId, input.timezone(), insertSlots(scheduleId, doctorId, input.slots()));
    }

    @Transactional
    public Schedule update(UUID doctorId, UUID scheduleId, JsonNode body) {
        Input input = validate(body);
        lockDoctor(doctorId);
        requireEditable(doctorId, scheduleId);
        requireFuture(input.slots());
        checkOverlaps(doctorId, scheduleId, input.slots());
        jdbc.update("UPDATE schedules SET timezone = ? WHERE schedule_id = ? AND doctor_id = ?", input.timezone(), scheduleId, doctorId);
        jdbc.update("DELETE FROM slots WHERE schedule_id = ?", scheduleId);
        return new Schedule(scheduleId, doctorId, input.timezone(), insertSlots(scheduleId, doctorId, input.slots()));
    }

    @Transactional
    public void delete(UUID doctorId, UUID scheduleId) {
        lockDoctor(doctorId);
        requireEditable(doctorId, scheduleId);
        jdbc.update("DELETE FROM slots WHERE schedule_id = ?", scheduleId);
        jdbc.update("DELETE FROM schedules WHERE schedule_id = ? AND doctor_id = ?", scheduleId, doctorId);
    }

    private void lockDoctor(UUID doctorId) {
        jdbc.update("INSERT INTO schedule_doctor_locks (doctor_id) VALUES (?) ON CONFLICT DO NOTHING", doctorId);
        jdbc.queryForObject("SELECT doctor_id FROM schedule_doctor_locks WHERE doctor_id = ? FOR UPDATE", UUID.class, doctorId);
    }
    private void requireEditable(UUID doctorId, UUID scheduleId) {
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM schedules WHERE schedule_id = ? AND doctor_id = ?", Integer.class, scheduleId, doctorId);
        if (exists == null || exists == 0) throw new ScheduleException(HttpStatus.NOT_FOUND, "SCHEDULE_NOT_FOUND", "Schedule not found.");
        Integer committed = jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE schedule_id = ? AND status <> 'FREE'", Integer.class, scheduleId);
        if (committed != null && committed > 0) throw new ScheduleException(HttpStatus.CONFLICT, "SCHEDULE_COMMITTED", "Schedule contains pending or booked slots.");
    }
    private void checkOverlaps(UUID doctorId, UUID excludedSchedule, List<Interval> intervals) {
        for (Interval interval : intervals) {
            Integer overlaps = excludedSchedule == null
                    ? jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE doctor_id = ? AND start_at < ? AND end_at > ?", Integer.class, doctorId, Timestamp.from(interval.end()), Timestamp.from(interval.start()))
                    : jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE doctor_id = ? AND schedule_id <> ? AND start_at < ? AND end_at > ?", Integer.class, doctorId, excludedSchedule, Timestamp.from(interval.end()), Timestamp.from(interval.start()));
            if (overlaps != null && overlaps > 0) throw conflict();
        }
    }
    private void requireFuture(List<Interval> intervals) {
        Instant now = Instant.now();
        if (intervals.stream().anyMatch(interval -> !interval.start().isAfter(now)))
            throw new ScheduleException(HttpStatus.BAD_REQUEST, "SLOT_IN_PAST", "Slot start must be in the future.");
    }
    private List<Slot> insertSlots(UUID scheduleId, UUID doctorId, List<Interval> intervals) {
        List<Slot> slots = new ArrayList<>();
        for (Interval interval : intervals) {
            UUID slotId = UUID.randomUUID();
            jdbc.update("INSERT INTO slots (slot_id, schedule_id, doctor_id, start_at, end_at, status) VALUES (?, ?, ?, ?, ?, 'FREE')", slotId, scheduleId, doctorId, Timestamp.from(interval.start()), Timestamp.from(interval.end()));
            slots.add(new Slot(slotId, doctorId, interval.start(), interval.end(), "FREE"));
        }
        return slots;
    }

    public List<Schedule> list(UUID doctorId) {
        var schedules = jdbc.query("SELECT schedule_id, timezone FROM schedules WHERE doctor_id = ? ORDER BY schedule_id", (rs, row) -> new ScheduleInfo(rs.getObject(1, UUID.class), rs.getString(2)), doctorId);
        return schedules.stream().map(schedule -> new Schedule(schedule.id(), doctorId, schedule.timezone(), jdbc.query("SELECT slot_id, start_at, end_at, status FROM slots WHERE schedule_id = ? ORDER BY start_at, slot_id", (rs, row) -> new Slot(rs.getObject(1, UUID.class), doctorId, rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant(), rs.getString(4)), schedule.id()))).toList();
    }

    private Input validate(JsonNode body) {
        if (body == null || !body.isObject() || !body.hasNonNull("timezone") || !body.get("timezone").isTextual() || !body.has("slots") || !body.get("slots").isArray() || body.get("slots").isEmpty()) throw invalid();
        String timezone = body.get("timezone").textValue();
        if (timezone.length() > 100) throw invalid();
        try { ZoneId.of(timezone); } catch (DateTimeException ex) { throw invalid(); }
        List<Interval> intervals = new ArrayList<>();
        for (JsonNode slot : body.get("slots")) {
            if (!slot.isObject() || !slot.hasNonNull("startAt") || !slot.get("startAt").isTextual() || !slot.hasNonNull("endAt") || !slot.get("endAt").isTextual()) throw invalid();
            try {
                Instant start = Instant.parse(slot.get("startAt").textValue());
                Instant end = Instant.parse(slot.get("endAt").textValue());
                if (!start.isBefore(end)) throw invalid();
                intervals.add(new Interval(start, end));
            } catch (DateTimeException ex) { throw invalid(); }
        }
        intervals.sort(Comparator.comparing(Interval::start));
        for (int i = 1; i < intervals.size(); i++) if (intervals.get(i).start().isBefore(intervals.get(i - 1).end())) throw conflict();
        return new Input(timezone, intervals);
    }
    private ScheduleException invalid() { return new ScheduleException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid schedule data."); }
    private ScheduleException conflict() { return new ScheduleException(HttpStatus.CONFLICT, "SCHEDULE_CONFLICT", "One or more slots overlap an existing interval."); }
    record Interval(Instant start, Instant end) {}
    record Input(String timezone, List<Interval> slots) {}
    record ScheduleInfo(UUID id, String timezone) {}
    public record Slot(UUID slotId, UUID doctorId, Instant startAt, Instant endAt, String status) {}
    public record Schedule(UUID scheduleId, UUID doctorId, String timezone, List<Slot> slots) {}
}
