package com.medirdv.insurance.soap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "insurance.shared-secret=12345678901234567890123456789012")
@AutoConfigureMockMvc
class MembershipEndpointTest {
    @Autowired MockMvc mvc;
    private String request(String number) { return "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body><i:CheckMembershipRequest><i:requestId>1</i:requestId><i:caller><i:callerId>profile</i:callerId><i:callerRole>PROFILE</i:callerRole></i:caller><i:patientId>1</i:patientId><i:memberNumber>" + number + "</i:memberNumber></i:CheckMembershipRequest></s:Body></s:Envelope>"; }
    @Test void membershipOutcomesAndAuthentication() throws Exception {
        for (String[] pair : new String[][] {{"DEMO-ACTIVE", "ACTIVE"}, {"DEMO-SECOND", "ACTIVE"}, {"DEMO-ACTIVE-02", "ACTIVE"}, {"DEMO-UNAVAILABLE", "ACTIVE"}, {"DEMO-INACTIVE", "INACTIVE"}, {"DEMO-INACTIVE-02", "INACTIVE"}, {"MISSING", "NOT_FOUND"}})
            mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).header("X-Service-Secret", "12345678901234567890123456789012").content(request(pair[0]))).andExpect(status().isOk()).andExpect(xpath("//*[local-name()='status']").string(pair[1]));
        mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).content(request("DEMO-ACTIVE"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).header("X-Service-Secret", "12345678901234567890123456789012").content("<!DOCTYPE a [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><a>&x;</a>")).andExpect(status().isBadRequest());
    }
}
