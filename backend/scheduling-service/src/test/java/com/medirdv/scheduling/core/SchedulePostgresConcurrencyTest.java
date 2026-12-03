package com.medirdv.scheduling.core;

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
    @Autowired SlotLifecycleService lifecycle;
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
    @Test void concurrentReservationsHaveOnlyOneWinner() throws Exception {
        UUID doctor = UUID.randomUUID();
        var body = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2035-01-01T10:00:00Z\",\"endAt\":\"2035-01-01T11:00:00Z\"}]}");
        UUID slot = schedules.create(doctor, body).slots().get(0).slotId();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Callable<String> one = () -> { start.await(); return lifecycle.apply("RESERVE", slot, UUID.randomUUID(), UUID.randomUUID(), "", UUID.randomUUID().toString()).code(); };
        try {
            var first = pool.submit(one); var second = pool.submit(one); start.countDown();
            assertEquals(java.util.Set.of("OK", "SLOT_UNAVAILABLE"), java.util.Set.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)));
            assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM slots WHERE slot_id = ?", String.class, slot));
        } finally { pool.shutdownNow(); }
    }
    @Test void reservationAndEditCannotBothSucceed() throws Exception {
        UUID doctor = UUID.randomUUID();
        var initial = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2035-01-02T10:00:00Z\",\"endAt\":\"2035-01-02T11:00:00Z\"}]}");
        var changed = mapper.readTree("{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2035-01-02T12:00:00Z\",\"endAt\":\"2035-01-02T13:00:00Z\"}]}");
        var schedule = schedules.create(doctor, initial);
        UUID slot = schedule.slots().get(0).slotId();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Callable<String> edit = () -> { start.await(); try { schedules.update(doctor, schedule.scheduleId(), changed); return "EDITED"; } catch (ScheduleException ex) { return "CONFLICT"; } };
        Callable<String> reserve = () -> { start.await(); return lifecycle.apply("RESERVE", slot, UUID.randomUUID(), UUID.randomUUID(), "", UUID.randomUUID().toString()).code(); };
        try {
            var first = pool.submit(edit); var second = pool.submit(reserve); start.countDown();
            String editResult = first.get(10, TimeUnit.SECONDS), reserveResult = second.get(10, TimeUnit.SECONDS);
            assertTrue((editResult.equals("EDITED") && reserveResult.equals("NOT_FOUND")) || (editResult.equals("CONFLICT") && reserveResult.equals("OK")));
        } finally { pool.shutdownNow(); }
    }
}
