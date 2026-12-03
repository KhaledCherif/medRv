package com.medirdv.insurance.soap;

import com.medirdv.insurance.core.DeclarationService;
import com.medirdv.insurance.core.EligibilityService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MembershipEndpoint.class)
class EligibilityFailureTest {
    @Autowired MockMvc mvc;
    @MockBean EligibilityService eligibility;
    @MockBean DeclarationService declarations;
    @Test void storageFailureIsSoapFaultNotRecordedUnavailableOutcome() throws Exception {
        when(eligibility.create(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenThrow(new DataAccessResourceFailureException("private database detail"));
        String body = "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body><i:CheckEligibilityRequest><i:requestId>r</i:requestId><i:caller><i:callerId>p</i:callerId><i:callerRole>PATIENT</i:callerRole></i:caller><i:patientId>p</i:patientId><i:member><i:memberNumber>DEMO-ACTIVE</i:memberNumber><i:givenName>Test</i:givenName><i:familyName>Patient</i:familyName></i:member><i:doctorId>d</i:doctorId><i:slotId>s</i:slotId><i:serviceCode>c</i:serviceCode><i:serviceDate>2026-12-10</i:serviceDate></i:CheckEligibilityRequest></s:Body></s:Envelope>";
        mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).header("X-Service-Secret", "abcdefghijklmnopqrstuvwxyz123456").content(body))
            .andExpect(status().isInternalServerError()).andExpect(xpath("//*[local-name()='code']").string("INTERNAL_ERROR"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private database detail"))));
    }
}
