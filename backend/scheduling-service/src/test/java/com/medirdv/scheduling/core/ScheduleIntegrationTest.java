package com.medirdv.scheduling.core;

import com.medirdv.scheduling.integration.DoctorIdentity;

import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    @Autowired ObjectMapper mapper;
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
    @Test void updatesAndDeletesOnlyOwnFreeSchedules() throws Exception {
        String response = mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(response).get("scheduleId").asText();
        mvc.perform(put("/api/v1/schedules/" + id).header("Authorization", "Bearer other").contentType("application/json").content(BODY)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/schedules/" + id).header("Authorization", "Bearer other")).andExpect(status().isNotFound());
        String changed = BODY.replace("09:00:00Z", "10:00:00Z").replace("09:30:00Z", "10:30:00Z");
        mvc.perform(put("/api/v1/schedules/" + id).header("Authorization", "Bearer doctor").contentType("application/json").content(changed))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scheduleId").value(id)).andExpect(jsonPath("$.slots[0].startAt").value("2030-01-01T10:00:00Z"));
        mvc.perform(delete("/api/v1/schedules/" + id).header("Authorization", "Bearer doctor")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer doctor")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(delete("/api/v1/schedules/" + id).header("Authorization", "Bearer doctor")).andExpect(status().isNotFound());
    }
    @Test void rejectsCommittedAndOverlappingEditsWithoutChanges() throws Exception {
        String first = mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andReturn().getResponse().getContentAsString();
        String firstId = mapper.readTree(first).get("scheduleId").asText();
        String later = BODY.replace("09:00:00Z", "10:00:00Z").replace("09:30:00Z", "10:30:00Z");
        String second = mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(later)).andReturn().getResponse().getContentAsString();
        String secondId = mapper.readTree(second).get("scheduleId").asText();
        mvc.perform(put("/api/v1/schedules/" + secondId).header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isConflict());
        jdbc.update("UPDATE slots SET status = 'PENDING' WHERE schedule_id = ?", UUID.fromString(firstId));
        mvc.perform(put("/api/v1/schedules/" + firstId).header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SCHEDULE_COMMITTED"));
        jdbc.update("UPDATE slots SET status = 'BOOKED' WHERE schedule_id = ?", UUID.fromString(firstId));
        mvc.perform(delete("/api/v1/schedules/" + firstId).header("Authorization", "Bearer doctor")).andExpect(status().isConflict());
        org.junit.jupiter.api.Assertions.assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM slots WHERE doctor_id = ?", Integer.class, DOCTOR));
    }
    @Test void rejectsPastSlotsOnCreationAndReplacementWithoutLosingExistingData() throws Exception {
        String response = mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(BODY)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(response).get("scheduleId").asText();
        String past = BODY.replace("2030-01-01", "2000-01-01");
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer doctor").contentType("application/json").content(past)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SLOT_IN_PAST"));
        mvc.perform(put("/api/v1/schedules/" + id).header("Authorization", "Bearer doctor").contentType("application/json").content(past)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer doctor")).andExpect(status().isOk()).andExpect(jsonPath("$[0].slots[0].startAt").value("2030-01-01T09:00:00Z"));
        jdbc.update("UPDATE slots SET start_at = ?, end_at = ? WHERE schedule_id = ?", java.sql.Timestamp.from(java.time.Instant.parse("2000-01-01T09:00:00Z")), java.sql.Timestamp.from(java.time.Instant.parse("2000-01-01T09:30:00Z")), UUID.fromString(id));
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer doctor")).andExpect(status().isOk()).andExpect(jsonPath("$[0].slots[0].startAt").value("2000-01-01T09:00:00Z"));
        mvc.perform(delete("/api/v1/schedules/" + id).header("Authorization", "Bearer doctor")).andExpect(status().isNoContent());
    }
}
