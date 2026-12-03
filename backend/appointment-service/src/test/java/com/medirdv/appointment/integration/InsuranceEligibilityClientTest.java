package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;
import com.medirdv.appointment.core.EligibilityInput;

import static org.assertj.core.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InsuranceEligibilityClientTest {
    @Test void mapsInsuranceOutcomesAndRejectsMismatchedResponses() throws Exception {
        UUID patient = UUID.randomUUID(), doctor = UUID.randomUUID(), slot = UUID.randomUUID(), checkId = UUID.randomUUID();
        var outcome = new java.util.concurrent.atomic.AtomicReference<>("COVERED");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/soap", exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean read = request.contains("GetEligibilityCheckRequest");
            assertThat(request).contains("<i:callerId>" + patient + "</i:callerId>");
            if (read) assertThat(request).contains(checkId.toString()); else assertThat(request).contains("A&amp;B", "<i:serviceDate>2026-12-11</i:serviceDate>");
            String name = read ? "GetEligibilityCheckResponse" : "CheckEligibilityResponse";
            String result = "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body><i:" + name + ">"
                    + tag("eligibilityCheckId", checkId.toString()) + tag("patientId", patient.toString()) + tag("doctorId", doctor.toString()) + tag("slotId", slot.toString())
                    + tag("outcome", outcome.get()) + tag("checkedAt", "2026-12-01T10:00:00Z") + tag("decisionRequired", outcome.get().equals("COVERED") ? "false" : "true")
                    + tag("serviceCode", "consultation") + tag("serviceDate", "2026-12-11") + "</i:" + name + "></s:Body></s:Envelope>";
            byte[] bytes = result.getBytes(StandardCharsets.UTF_8); exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            var client = new InsuranceEligibilityClient("http://127.0.0.1:" + server.getAddress().getPort() + "/soap", "test-only-insurance-secret-123456789");
            var input = new EligibilityInput(doctor, slot, new EligibilityInput.Member("A&B", "Test", "Patient", null, null), "consultation", LocalDate.parse("2026-12-11"));
            for (String value : new String[]{"COVERED", "NOT_COVERED", "SERVICE_UNAVAILABLE"}) {
                outcome.set(value); var result = client.check(patient, input);
                assertThat(result.outcome()).isEqualTo(value); assertThat(result.decisionRequired()).isEqualTo(!value.equals("COVERED"));
            }
            assertThat(client.read(patient, checkId).serviceDate()).isEqualTo(LocalDate.parse("2026-12-11"));
            var wrong = new EligibilityInput(doctor, UUID.randomUUID(), input.member(), input.serviceCode(), input.serviceDate());
            assertThatThrownBy(() -> client.check(patient, wrong)).isInstanceOf(AppointmentException.class);
        } finally { server.stop(0); }
    }
    private static String tag(String n, String v) { return "<i:" + n + ">" + v + "</i:" + n + ">"; }
}
