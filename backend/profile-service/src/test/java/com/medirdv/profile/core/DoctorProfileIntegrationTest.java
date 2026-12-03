package com.medirdv.profile.core;

import com.medirdv.profile.integration.PatientIdentity;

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
class DoctorProfileIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean PatientIdentity identity;
    private static final String PATH = "/api/v1/doctors/me";
    private static final String SPECIALTY = "4d4ab929-2358-44e2-8e06-7d57c8220a16";
    private static final UUID DOCTOR = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("10000000-0000-0000-0000-000000000002");

    @BeforeEach void setup() {
        jdbc.update("DELETE FROM doctor_specialties");
        jdbc.update("DELETE FROM doctor_profiles");
        when(identity.requireDoctor("Bearer doctor")).thenReturn(DOCTOR);
        when(identity.requireDoctor("Bearer other")).thenReturn(OTHER);
        when(identity.requireDoctor("Bearer patient")).thenThrow(new ProfileException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Required role missing."));
    }
    @Test void createsUpdatesAndPreservesOptionalFieldsWithOwnership() throws Exception {
        mvc.perform(get("/api/v1/specialties")).andExpect(status().isOk()).andExpect(jsonPath("$[0].specialtyId").exists());
        mvc.perform(get(PATH).header("Authorization", "Bearer doctor")).andExpect(status().isNotFound());
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Dr Synthetic\",\"bio\":\"About\",\"phone\":\"123\",\"timezone\":\"Africa/Tunis\",\"specialtyIds\":[\"" + SPECIALTY + "\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.specialties[0].specialtyId").value(SPECIALTY));
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Dr Updated\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("123")).andExpect(jsonPath("$.bio").value("About")).andExpect(jsonPath("$.specialties[0].specialtyId").value(SPECIALTY));
        mvc.perform(get(PATH).header("Authorization", "Bearer other")).andExpect(status().isNotFound());
        mvc.perform(get(PATH).header("Authorization", "Bearer patient")).andExpect(status().isForbidden());
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Dr Updated\",\"bio\":\"\",\"specialtyIds\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bio").value("")).andExpect(jsonPath("$.specialties").isEmpty());
    }
    @Test void rejectsInvalidSpecialtyOrTimezoneWithoutSaving() throws Exception {
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Dr Original\"}")).andExpect(status().isOk());
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Changed\",\"specialtyIds\":[\"00000000-0000-0000-0000-000000000099\"]}")).andExpect(status().isBadRequest());
        mvc.perform(put(PATH).header("Authorization", "Bearer doctor").contentType("application/json").content("{\"displayName\":\"Changed\",\"timezone\":\"invalid\"}")).andExpect(status().isBadRequest());
        mvc.perform(get(PATH).header("Authorization", "Bearer doctor")).andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Dr Original"));
    }
}
