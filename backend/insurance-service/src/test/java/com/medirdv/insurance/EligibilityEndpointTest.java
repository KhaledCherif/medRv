package com.medirdv.insurance;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;
import java.io.StringReader;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EligibilityEndpointTest {
    private static final String SECRET = "abcdefghijklmnopqrstuvwxyz123456";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private String soap(String body) { return "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body>" + body + "</s:Body></s:Envelope>"; }
    private String caller(String id) { return "<i:requestId>request</i:requestId><i:caller><i:callerId>" + id + "</i:callerId><i:callerRole>PATIENT</i:callerRole></i:caller>"; }
    private String create(String member) { return soap("<i:CheckEligibilityRequest>" + caller("patient-1") + "<i:patientId>patient-1</i:patientId><i:member><i:memberNumber>" + member + "</i:memberNumber><i:givenName>Test</i:givenName><i:familyName>Patient</i:familyName></i:member><i:doctorId>doctor-1</i:doctorId><i:slotId>slot-1</i:slotId><i:serviceCode>consultation</i:serviceCode><i:serviceDate>2026-12-10</i:serviceDate></i:CheckEligibilityRequest>"); }
    private String read(String id, String patient) { return soap("<i:GetEligibilityCheckRequest>" + caller(patient) + "<i:eligibilityCheckId>" + id + "</i:eligibilityCheckId></i:GetEligibilityCheckRequest>"); }
    private MvcResult send(String body, String secret) throws Exception { return mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).header("X-Service-Secret", secret).content(body)).andReturn(); }
    private String field(MvcResult result, String name) throws Exception { var f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true); return f.newDocumentBuilder().parse(new InputSource(new StringReader(result.getResponse().getContentAsString()))).getElementsByTagNameNS("urn:medirdv:insurance-service:v1", name).item(0).getTextContent(); }

    @Test void persistsOutcomesAndProtectsPatientOwnership() throws Exception {
        for (String[] pair : new String[][] {{"DEMO-ACTIVE", "COVERED"}, {"DEMO-SECOND", "NOT_COVERED"}, {"DEMO-UNAVAILABLE", "SERVICE_UNAVAILABLE"}}) {
            MvcResult result = send(create(pair[0]), SECRET);
            assertEquals(200, result.getResponse().getStatus()); assertEquals(pair[1], field(result, "outcome"));
            assertEquals(!pair[1].equals("COVERED"), Boolean.parseBoolean(field(result, "decisionRequired")));
            assertEquals(900, Instant.parse(field(result, "decisionExpiresAt")).getEpochSecond() - Instant.parse(field(result, "checkedAt")).getEpochSecond());
            String id = field(result, "eligibilityCheckId");
            MvcResult retrieved = send(read(id, "patient-1"), SECRET);
            assertEquals(200, retrieved.getResponse().getStatus()); assertEquals(pair[1], field(retrieved, "outcome"));
            assertEquals(404, send(read(id, "patient-2"), SECRET).getResponse().getStatus());
        }
        assertEquals(403, send(create("DEMO-ACTIVE"), "12345678901234567890123456789012").getResponse().getStatus());
        assertEquals(401, send(create("DEMO-ACTIVE"), "bad").getResponse().getStatus());
        assertEquals(403, send(create("DEMO-ACTIVE").replace("<i:patientId>patient-1</i:patientId>", "<i:patientId>patient-2</i:patientId>"), SECRET).getResponse().getStatus());
        assertEquals(400, send(create("DEMO-ACTIVE").replace("<i:serviceCode>consultation</i:serviceCode>", ""), SECRET).getResponse().getStatus());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM eligibility_checks", Integer.class) >= 3);
    }
}
