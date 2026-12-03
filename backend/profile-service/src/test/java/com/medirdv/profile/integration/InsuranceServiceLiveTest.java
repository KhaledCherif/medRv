package com.medirdv.profile.integration;

import com.medirdv.profile.core.ProfileException;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "PROFILE_TEST_INSURANCE_URL", matches = ".+")
@SpringBootTest(properties = {"profile.insurance-url=${PROFILE_TEST_INSURANCE_URL}", "profile.insurance-secret=${INSURANCE_SHARED_SECRET}"})
@AutoConfigureMockMvc
class InsuranceServiceLiveTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean PatientIdentity identity;
    @Test void checksRealInsuranceSoapService() {
        MembershipClient client = new MembershipClient(System.getenv("PROFILE_TEST_INSURANCE_URL"), System.getenv("INSURANCE_SHARED_SECRET"));
        UUID patient = UUID.randomUUID();
        client.verify(patient, "DEMO-ACTIVE");
        assertEquals("MEMBERSHIP_INACTIVE", assertThrows(ProfileException.class, () -> client.verify(patient, "DEMO-INACTIVE")).code());
        assertEquals("MEMBERSHIP_NOT_FOUND", assertThrows(ProfileException.class, () -> client.verify(patient, "DEMO-MISSING")).code());
    }

    @Test void profileRestUsesRealSoapAndPreservesDataOnFailure() throws Exception {
        UUID patient = UUID.randomUUID();
        when(identity.requirePatient("Bearer live-test")).thenReturn(patient);
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer live-test").contentType("application/json").content("{\"firstName\":\"Test\",\"lastName\":\"Patient\",\"insuranceNumber\":\"DEMO-ACTIVE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.insuranceNumber").value("DEMO-ACTIVE"));
        String ciphertext = jdbc.queryForObject("SELECT insurance_number_encrypted FROM patient_profiles WHERE patient_id = ?", String.class, patient);
        assertNotNull(ciphertext); assertFalse(ciphertext.contains("DEMO-ACTIVE"));
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer live-test").contentType("application/json").content("{\"firstName\":\"Changed\",\"insuranceNumber\":\"DEMO-INACTIVE\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("MEMBERSHIP_INACTIVE"));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer live-test")).andExpect(jsonPath("$.firstName").value("Test"));
        assertEquals(ciphertext, jdbc.queryForObject("SELECT insurance_number_encrypted FROM patient_profiles WHERE patient_id = ?", String.class, patient));
    }
}
