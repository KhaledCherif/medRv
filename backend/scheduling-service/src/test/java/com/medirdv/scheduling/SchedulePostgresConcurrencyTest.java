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
}
