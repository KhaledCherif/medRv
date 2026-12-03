package com.medirdv.scheduling.api;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AvailabilityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private static final UUID DOCTOR = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID SCHEDULE = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private String path() { return "/api/v1/doctors/" + DOCTOR + "/slots"; }
    @BeforeEach void setup() {
        jdbc.update("DELETE FROM slots"); jdbc.update("DELETE FROM schedules"); jdbc.update("DELETE FROM schedule_doctor_locks");
        jdbc.update("INSERT INTO schedules (schedule_id, doctor_id, timezone) VALUES (?, ?, 'UTC')", SCHEDULE, DOCTOR);
        slot(DOCTOR, "2035-01-01T08:59:00Z", "FREE");
        slot(DOCTOR, "2035-01-01T09:00:00Z", "FREE");
        slot(DOCTOR, "2035-01-01T09:10:00Z", "PENDING");
        slot(DOCTOR, "2035-01-01T09:20:00Z", "BOOKED");
        slot(DOCTOR, "2035-01-01T09:30:00Z", "FREE");
        slot(DOCTOR, "2035-01-01T10:00:00Z", "FREE");
        slot(OTHER, "2035-01-01T09:15:00Z", "FREE");
        slot(DOCTOR, "2000-01-01T09:00:00Z", "FREE");
    }
    private void slot(UUID doctor, String start, String status) {
        Instant at = Instant.parse(start);
        jdbc.update("INSERT INTO slots (slot_id, schedule_id, doctor_id, start_at, end_at, status) VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), SCHEDULE, doctor, Timestamp.from(at), Timestamp.from(at.plusSeconds(300)), status);
    }
    @Test void onlyReturnsFutureFreeSlotsForDoctorWithinStartBoundaries() throws Exception {
        mvc.perform(get(path()).param("from", "2035-01-01T10:00:00+01:00").param("to", "2035-01-01T10:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].startAt").value("2035-01-01T09:00:00Z"))
                .andExpect(jsonPath("$[1].startAt").value("2035-01-01T09:30:00Z"))
                .andExpect(jsonPath("$[0].status").value("FREE"))
                .andExpect(jsonPath("$[0].timezone").value("UTC"));
        mvc.perform(get(path()).param("from", "2000-01-01T00:00:00Z").param("to", "2000-01-02T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/v1/doctors/00000000-0000-0000-0000-000000000099/slots").param("from", "2035-01-01T09:00:00Z").param("to", "2035-01-01T10:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }
    @Test void rejectsMissingInvalidOrReversedRangesAndDoctorIds() throws Exception {
        mvc.perform(get(path())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get(path()).param("from", "2035-01-01T10:00:00Z").param("to", "2035-01-01T09:00:00Z")).andExpect(status().isBadRequest());
        mvc.perform(get(path()).param("from", "2035-01-01T09:00:00").param("to", "2035-01-01T10:00:00Z")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/doctors/invalid/slots").param("from", "2035-01-01T09:00:00Z").param("to", "2035-01-01T10:00:00Z")).andExpect(status().isBadRequest());
    }
}
