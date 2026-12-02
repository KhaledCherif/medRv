package com.medirdv.scheduling;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ScheduleIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean DoctorIdentity identity;
    private static final UUID DOCTOR = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final String BODY = "{\"timezone\":\"Africa/Tunis\",\"slots\":[{\"startAt\":\"2030-01-01T09:00:00Z\",\"endAt\":\"2030-01-01T09:30:00Z\"}]}";
    @BeforeEach void setup() {
        jdbc.update("DELETE FROM slots"); jdbc.update("DELETE FROM schedules"); jdbc.update("DELETE FROM schedule_doctor_locks");
        when(identity.requireDoctor("Bearer doctor")).thenReturn(DOCTOR);
        when(identity.requireDoctor("Bearer other")).thenReturn(OTHER);
        when(identity.requireDoctor("Bearer patient")).thenThrow(new ScheduleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctor role required."));
    }
    @Test void createsFreeSlotsAndListsOnlyOwnSchedules() throws Exception {
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.doctorId").value(DOCTOR.toString())).andExpect(jsonPath("$.slots[0].status").value("FREE"));
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer doctor"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].timezone").value("Africa/Tunis")).andExpect(jsonPath("$[0].slots[0].startAt").value("2030-01-01T09:00:00Z"));
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer other")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer patient")).andExpect(status().isForbidden());
    }
    @Test void rejectsOverlapsAndInvalidIntervalsButAllowsAdjacentAndOtherDoctors() throws Exception {
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer other").contentType("application/json").content(BODY)).andExpect(status().isCreated());
        String adjacent = BODY.replace("09:00:00Z", "09:30:00Z").replace("09:30:00Z\"}]", "10:00:00Z\"}]");
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(adjacent)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY.replace("Africa/Tunis", "invalid"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY.replace("09:30:00Z", "09:00:00Z"))).andExpect(status().isBadRequest());
        String internalOverlap = "{\"timezone\":\"UTC\",\"slots\":[{\"startAt\":\"2031-01-01T09:00:00Z\",\"endAt\":\"2031-01-01T10:00:00Z\"},{\"startAt\":\"2031-01-01T09:30:00Z\",\"endAt\":\"2031-01-01T10:30:00Z\"}]}";
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(internalOverlap)).andExpect(status().isConflict());
    }
}
