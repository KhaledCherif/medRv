package com.medirdv.scheduling;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfSystemProperty(named = "scheduling.postgres.test", matches = "true")
class SchedulePostgresConcurrencyTest {
    @Autowired ScheduleService schedules;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Test void overlappingConcurrentCreatesHaveOneWinner() throws Exception {
        UUID doctor = UUID.randomUUID();
        var body = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2030-01-01T09:00:00Z\",\"endAt\":\"2030-01-01T10:00:00Z\"}]}");
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Callable<Integer> create = () -> { start.await(); try { schedules.create(doctor, body); return 201; } catch (ScheduleException ex) { return ex.status.value(); } };
        try {
            var first = pool.submit(create); var second = pool.submit(create); start.countDown();
            assertEquals(java.util.Set.of(201, HttpStatus.CONFLICT.value()), java.util.Set.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE doctor_id = ?", Integer.class, doctor));
        } finally { pool.shutdownNow(); }
    }
    @Test void concurrentEditAndCreateCannotIntroduceAnOverlap() throws Exception {
        UUID doctor = UUID.randomUUID();
        var initial = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2032-01-01T08:00:00Z\",\"endAt\":\"2032-01-01T09:00:00Z\"}]}");
        var target = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2032-01-01T10:00:00Z\",\"endAt\":\"2032-01-01T11:00:00Z\"}]}");
        UUID scheduleId = schedules.create(doctor, initial).scheduleId();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Callable<Integer> edit = () -> { start.await(); try { schedules.update(doctor, scheduleId, target); return 200; } catch (ScheduleException ex) { return ex.status.value(); } };
        Callable<Integer> create = () -> { start.await(); try { schedules.create(doctor, target); return 201; } catch (ScheduleException ex) { return ex.status.value(); } };
        try {
            var first = pool.submit(edit); var second = pool.submit(create); start.countDown();
            int editStatus = first.get(10, TimeUnit.SECONDS), createStatus = second.get(10, TimeUnit.SECONDS);
            assertTrue((editStatus == 200 && createStatus == 409) || (editStatus == 409 && createStatus == 201));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE doctor_id = ? AND start_at = ?", Integer.class, doctor, java.sql.Timestamp.from(java.time.Instant.parse("2032-01-01T10:00:00Z"))));
        } finally { pool.shutdownNow(); }
    }
}
