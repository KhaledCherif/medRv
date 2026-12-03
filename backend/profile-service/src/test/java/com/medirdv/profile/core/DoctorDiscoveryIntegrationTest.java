package com.medirdv.profile.core;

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
class DoctorDiscoveryIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private static final UUID FIRST = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID SPECIALTY = UUID.fromString("4d4ab929-2358-44e2-8e06-7d57c8220a16");

    @BeforeEach void setup() {
        jdbc.update("DELETE FROM doctor_specialties");
        jdbc.update("DELETE FROM doctor_profiles");
        jdbc.update("INSERT INTO doctor_profiles (doctor_id, user_id, display_name, bio, phone, timezone) VALUES (?, ?, ?, ?, ?, ?)", FIRST, UUID.randomUUID(), "Dr Alice", "Bio", "123", "Africa/Tunis");
        jdbc.update("INSERT INTO doctor_profiles (doctor_id, user_id, display_name) VALUES (?, ?, ?)", SECOND, UUID.randomUUID(), "Dr Bob");
        jdbc.update("INSERT INTO doctor_specialties (doctor_id, specialty_id) VALUES (?, ?)", FIRST, SPECIALTY);
    }
    @Test void searchesByNameAndSpecialtyWithPaginationAndPublicFields() throws Exception {
        mvc.perform(get("/api/v1/doctors").param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.items[0].displayName").value("Dr Alice"))
                .andExpect(jsonPath("$.items[0].phone").doesNotExist()).andExpect(jsonPath("$.items[0].userId").doesNotExist());
        mvc.perform(get("/api/v1/doctors").param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].displayName").value("Dr Bob"));
        mvc.perform(get("/api/v1/doctors").param("q", "aLIc").param("specialtyId", SPECIALTY.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].specialties[0].specialtyId").value(SPECIALTY.toString()));
        mvc.perform(get("/api/v1/doctors").param("q", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.items").isEmpty());
    }
    @Test void getsPublicDetailAndRejectsInvalidQueries() throws Exception {
        mvc.perform(get("/api/v1/doctors/" + FIRST)).andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("123"))
                .andExpect(jsonPath("$.userId").doesNotExist()).andExpect(jsonPath("$.specialties[0].name").exists());
        mvc.perform(get("/api/v1/doctors/00000000-0000-0000-0000-000000000099")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/doctors").param("specialtyId", "not-a-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/doctors").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/doctors").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/doctors").param("q", "x".repeat(101))).andExpect(status().isBadRequest());
    }
}
