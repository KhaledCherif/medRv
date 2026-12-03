package com.medirdv.profile.core;

import com.medirdv.profile.integration.MembershipClient;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PatientProfileIntegrationTest {
    private static final UUID PATIENT = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PatientProfileService profiles;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
    @MockBean PatientIdentity identity;
    @MockBean MembershipClient membership;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM patient_profiles");
        when(identity.requirePatient("Bearer patient")).thenReturn(PATIENT);
        when(identity.requirePatient("Bearer other")).thenReturn(OTHER);
        when(identity.requirePatient("Bearer doctor")).thenThrow(new ProfileException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Patient role required."));
    }

    @Test
    void createsAndPreservesOmittedFieldsAndIsolatesPatients() throws Exception {
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer patient")).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Sam\",\"lastName\":\"Test\",\"phone\":\"123\",\"address\":\"Example\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("123")).andExpect(jsonPath("$.address").doesNotExist());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Alex\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lastName").value("Test")).andExpect(jsonPath("$.phone").value("123"));
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Alex\",\"lastName\":\"Updated\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("123"));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer other")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer doctor")).andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertEquals("Example", jdbc.queryForObject("SELECT address FROM patient_profiles WHERE patient_id = ?", String.class, PATIENT));
    }

    @Test
    void rejectsInvalidAndInsuranceUpdatesWithoutSavingAnyFields() throws Exception {
        doThrow(new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "MEMBERSHIP_VERIFICATION_UNAVAILABLE", "Unavailable")).when(membership).verify(any(), anyString());
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Sam\",\"lastName\":\"Test\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"phone\":null}")).andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Changed\",\"insuranceNumber\":\"synthetic\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer patient"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Sam")).andExpect(jsonPath("$.insuranceNumber").doesNotExist());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer other").contentType("application/json").content("{\"phone\":\"1\"}")).andExpect(status().isNotFound());
    }

    @Test
    void savesVerifiedInsuranceEncryptedAndPreservesIt() throws Exception {
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Sam\",\"lastName\":\"Test\",\"insuranceNumber\":\"DEMO-ACTIVE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.insuranceNumber").value("DEMO-ACTIVE"));
        String stored = jdbc.queryForObject("SELECT insurance_number_encrypted FROM patient_profiles WHERE patient_id = ?", String.class, PATIENT);
        org.junit.jupiter.api.Assertions.assertNotNull(stored);
        org.junit.jupiter.api.Assertions.assertFalse(stored.contains("DEMO-ACTIVE"));
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Alex\"}")).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(stored, jdbc.queryForObject("SELECT insurance_number_encrypted FROM patient_profiles WHERE patient_id = ?", String.class, PATIENT));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer patient")).andExpect(header().string("Cache-Control", "no-store")).andExpect(jsonPath("$.insuranceNumber").value("DEMO-ACTIVE"));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer other")).andExpect(status().isNotFound());
        doThrow(new ProfileException(HttpStatus.UNPROCESSABLE_ENTITY, "MEMBERSHIP_INACTIVE", "Inactive")).when(membership).verify(any(), anyString());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Changed\",\"insuranceNumber\":\"DEMO-INACTIVE\"}")).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("MEMBERSHIP_INACTIVE"));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer patient")).andExpect(jsonPath("$.firstName").value("Alex"));
    }

    @Test
    void preventsAnotherPatientClaimingNumberWithoutSavingOtherChanges() throws Exception {
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"firstName\":\"Sam\",\"lastName\":\"Test\",\"insuranceNumber\":\"DEMO-ACTIVE\"}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/patients/me").header("Authorization", "Bearer other").contentType("application/json").content("{\"firstName\":\"Other\",\"lastName\":\"Test\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer other").contentType("application/json").content("{\"firstName\":\"Changed\",\"insuranceNumber\":\"DEMO-ACTIVE\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSURANCE_NUMBER_IN_USE"));
        mvc.perform(get("/api/v1/patients/me").header("Authorization", "Bearer other")).andExpect(jsonPath("$.firstName").value("Other")).andExpect(jsonPath("$.insuranceNumber").doesNotExist());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"insuranceNumber\":\"DEMO-ACTIVE\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer patient").contentType("application/json").content("{\"insuranceNumber\":\"DEMO-SECOND\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/patients/me").header("Authorization", "Bearer other").contentType("application/json").content("{\"insuranceNumber\":\"DEMO-ACTIVE\"}")).andExpect(status().isOk());
    }

    @Test
    void concurrentClaimsHaveOnlyOneWinner() throws Exception {
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        var data = mapper.readTree("{\"firstName\":\"Test\",\"lastName\":\"Patient\",\"insuranceNumber\":\"DEMO-ACTIVE\"}");
        try {
            java.util.concurrent.Callable<String> first = () -> claim(start, PATIENT, data);
            java.util.concurrent.Callable<String> second = () -> claim(start, OTHER, data);
            var a = executor.submit(first); var b = executor.submit(second); start.countDown();
            var results = java.util.List.of(a.get(10, java.util.concurrent.TimeUnit.SECONDS), b.get(10, java.util.concurrent.TimeUnit.SECONDS));
            org.junit.jupiter.api.Assertions.assertEquals(1, results.stream().filter("OK"::equals).count());
            org.junit.jupiter.api.Assertions.assertEquals(1, results.stream().filter("INSURANCE_NUMBER_IN_USE"::equals).count());
        } finally { executor.shutdownNow(); }
    }

    private String claim(java.util.concurrent.CountDownLatch start, UUID patient, com.fasterxml.jackson.databind.JsonNode data) throws Exception {
        start.await();
        try { profiles.save(patient, data, true); return "OK"; }
        catch (ProfileException ex) { return ex.code; }
    }
}
