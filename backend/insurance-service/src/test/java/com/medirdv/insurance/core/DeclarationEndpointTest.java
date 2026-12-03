package com.medirdv.insurance.core;

import java.io.StringReader;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.xml.sax.InputSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
class DeclarationEndpointTest {
    private static final String SECRET = "abcdefghijklmnopqrstuvwxyz123456";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EligibilityService eligibility;
    @Autowired DeclarationWriter writer;
    private String wrap(String body) { return "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body>" + body + "</s:Body></s:Envelope>"; }
    private String caller(String role, String id) { return "<i:requestId>request</i:requestId><i:caller><i:callerId>" + id + "</i:callerId><i:callerRole>" + role + "</i:callerRole></i:caller>"; }
    private String submit(String key, String appointment, String eligibilityId, String member) {
        return wrap("<i:SubmitDeclarationRequest>" + caller("SERVICE", "appointment-service") + "<i:idempotencyKey>" + key + "</i:idempotencyKey><i:appointmentId>" + appointment + "</i:appointmentId><i:patientId>patient-1</i:patientId><i:eligibilityCheckId>" + eligibilityId + "</i:eligibilityCheckId><i:serviceCode>consultation</i:serviceCode><i:serviceDate>2026-12-10</i:serviceDate></i:SubmitDeclarationRequest>");
    }
    private String read(String id, String role, String actor) { return wrap("<i:GetDeclarationStatusRequest>" + caller(role, actor) + "<i:declarationId>" + id + "</i:declarationId></i:GetDeclarationStatusRequest>"); }
    private MvcResult send(String body, String secret) throws Exception { return mvc.perform(post("/soap/insurance/v1").contentType(MediaType.TEXT_XML).header("X-Service-Secret", secret).content(body)).andReturn(); }
    private String field(MvcResult result, String name) throws Exception { var f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true); return f.newDocumentBuilder().parse(new InputSource(new StringReader(result.getResponse().getContentAsString()))).getElementsByTagNameNS("urn:medirdv:insurance-service:v1", name).item(0).getTextContent(); }
    private void validate(MvcResult result, String element) throws Exception {
        var factory = DocumentBuilderFactory.newInstance(); factory.setNamespaceAware(true);
        var doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(result.getResponse().getContentAsString())));
        var schemaFactory = javax.xml.validation.SchemaFactory.newInstance(javax.xml.XMLConstants.W3C_XML_SCHEMA_NS_URI);
        try (var schema = getClass().getResourceAsStream("/contract/insurance-service-types.xsd")) {
            schemaFactory.newSchema(new javax.xml.transform.stream.StreamSource(schema)).newValidator().validate(new javax.xml.transform.dom.DOMSource(doc.getElementsByTagNameNS("urn:medirdv:insurance-service:v1", element).item(0)));
        }
    }
    @Test void declarationIsIdempotentAndVisibleOnlyToParticipants() throws Exception {
        String check = eligibility.create("patient-1", "doctor-1", "slot-1", "DEMO-ACTIVE", "consultation", java.time.LocalDate.parse("2026-12-10")).id().toString();
        String body = submit("key-1", "appt-1", check, "DEMO-ACTIVE");
        var first = send(body, SECRET); assertEquals(200, first.getResponse().getStatus()); validate(first, "SubmitDeclarationResponse");
        String id = field(first, "declarationId"); assertEquals("ACCEPTED", field(first, "status"));
        var retry = send(body.replace("<i:requestId>request", "<i:requestId>retry"), SECRET); assertEquals(id, field(retry, "declarationId"));
        assertEquals(409, send(submit("key-1", "different", check, "DEMO-ACTIVE"), SECRET).getResponse().getStatus());
        assertEquals(409, send(submit("key-1", "appt-1", check, "DEMO-SECOND").replace("<i:serviceCode>consultation", "<i:serviceCode>different"), SECRET).getResponse().getStatus());
        assertEquals(409, send(submit("key-2", "appt-1", check, "DEMO-ACTIVE"), SECRET).getResponse().getStatus());
        var patient = send(read(id, "PATIENT", "patient-1"), SECRET); assertEquals(200, patient.getResponse().getStatus()); validate(patient, "GetDeclarationStatusResponse");
        assertEquals(200, send(read(id, "DOCTOR", "doctor-1"), SECRET).getResponse().getStatus());
        assertEquals(404, send(read(id, "PATIENT", "patient-2"), SECRET).getResponse().getStatus());
        assertEquals(403, send(body, "12345678901234567890123456789012").getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM declarations WHERE appointment_id = 'appt-1'", Integer.class));
    }
    @Test void rejectedUnavailableAndInvalidContext() throws Exception {
        String check = eligibility.create("patient-1", "doctor-1", "slot-2", "DEMO-SECOND", "consultation", java.time.LocalDate.parse("2026-12-10")).id().toString();
        var rejected = send(submit("key-reject", "appt-reject", check, "DEMO-SECOND"), SECRET);
        assertEquals(200, rejected.getResponse().getStatus()); assertEquals("REJECTED", field(rejected, "status"));
        String unavailableCheck = eligibility.create("patient-1", "doctor-1", "slot-unavailable", "DEMO-UNAVAILABLE", "consultation", java.time.LocalDate.parse("2026-12-10")).id().toString();
        var unavailable = send(submit("key-unavailable", "appt-unavailable", unavailableCheck, "DEMO-UNAVAILABLE"), SECRET);
        assertEquals(503, unavailable.getResponse().getStatus()); assertEquals("PROVIDER_UNAVAILABLE", field(unavailable, "code"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM declarations WHERE appointment_id = 'appt-unavailable'", Integer.class));
        assertEquals(400, send(submit("key-bad", "appt-bad", check, "DEMO-ACTIVE").replace("<i:serviceCode>consultation", "<i:serviceCode>other"), SECRET).getResponse().getStatus());
        assertEquals(400, send(submit("key-member", "appt-member", check, "DEMO-ACTIVE").replace("<i:patientId>patient-1", "<i:patientId>patient-other"), SECRET).getResponse().getStatus());
    }
    @Test void additionalCoveredMemberProducesAcceptedDeclaration() throws Exception {
        String check = eligibility.create("patient-1", "doctor-1", "slot-extra", "DEMO-ACTIVE-02", "consultation", java.time.LocalDate.parse("2026-12-10")).id().toString();
        var result = send(submit("key-extra", "appt-extra", check, "DEMO-ACTIVE-02"), SECRET);
        assertEquals(200, result.getResponse().getStatus());
        assertEquals("ACCEPTED", field(result, "status"));
    }
    @Test void concurrentRetriesCreateOneDeclaration() throws Exception {
        String check = eligibility.create("patient-1", "doctor-1", "slot-concurrent", "DEMO-ACTIVE", "consultation", java.time.LocalDate.parse("2026-12-10")).id().toString();
        String body = submit("key-concurrent", "appt-concurrent", check, "DEMO-ACTIVE");
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var gate = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<MvcResult> call = () -> { gate.await(); return send(body, SECRET); };
            var one = executor.submit(call); var two = executor.submit(call); gate.countDown();
            var a = one.get(10, java.util.concurrent.TimeUnit.SECONDS); var b = two.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(200, a.getResponse().getStatus()); assertEquals(200, b.getResponse().getStatus());
            assertEquals(field(a, "declarationId"), field(b, "declarationId"));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM declarations WHERE appointment_id = 'appt-concurrent'", Integer.class));
        } finally { executor.shutdownNow(); }
    }
    @Test void temporaryFailureCanBeRetriedWithSameKeyAfterRecovery() {
        var date = java.time.LocalDate.parse("2026-12-10");
        var check = eligibility.create("patient-recovery", "doctor-1", "slot-recovery", "DEMO-UNAVAILABLE", "consultation", date);
        var input = new DeclarationService.Input("key-recovery", "appt-recovery", "patient-recovery", check.id(), "consultation", date);
        var unavailable = new DeclarationService(jdbc, writer, SECRET, true);
        var recovered = new DeclarationService(jdbc, writer, SECRET, false);
        assertThrows(DeclarationService.Unavailable.class, () -> unavailable.submit(input));
        var result = recovered.submit(input);
        assertEquals("REJECTED", result.status());
        assertEquals(result.id(), recovered.submit(input).id());
    }
    @Test void legacyChecksAndFormerMemberPayloadAreRejectedSafely() throws Exception {
        var check = eligibility.create("patient-1", "doctor-1", "slot-legacy", "DEMO-ACTIVE", "consultation", java.time.LocalDate.parse("2026-12-10"));
        jdbc.update("UPDATE eligibility_checks SET declaration_simulation = NULL WHERE check_id = ?", check.id());
        var request = submit("legacy-key", "legacy-appt", check.id().toString(), "DEMO-ACTIVE");
        assertEquals(400, send(request, SECRET).getResponse().getStatus());
        var oldPayload = request.replace("<i:serviceCode>", "<i:member><i:memberNumber>DEMO-ACTIVE</i:memberNumber><i:givenName>Test</i:givenName><i:familyName>Patient</i:familyName></i:member><i:serviceCode>");
        assertEquals(400, send(oldPayload, SECRET).getResponse().getStatus());
    }
}
