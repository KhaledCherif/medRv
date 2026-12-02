package com.medirdv.appointment;

import static org.assertj.core.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InsuranceEligibilityClientTest {
    @Test void mapsInsuranceOutcomesAndRejectsMismatchedResponses() throws Exception {
        UUID patient = UUID.randomUUID(), doctor = UUID.randomUUID(), slot = UUID.randomUUID();
        var outcome = new java.util.concurrent.atomic.AtomicReference<>("COVERED");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/soap", exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(request).contains("<i:callerId>" + patient + "</i:callerId>", "A&amp;B", "<i:serviceDate>2026-12-11</i:serviceDate>");
            String result = "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body><i:CheckEligibilityResponse>"
                    + tag("eligibilityCheckId", UUID.randomUUID().toString()) + tag("patientId", patient.toString()) + tag("doctorId", doctor.toString()) + tag("slotId", slot.toString())
                    + tag("outcome", outcome.get()) + tag("checkedAt", "2026-12-01T10:00:00Z") + tag("decisionRequired", outcome.get().equals("COVERED") ? "false" : "true")
                    + tag("serviceCode", "consultation") + tag("serviceDate", "2026-12-11") + "</i:CheckEligibilityResponse></s:Body></s:Envelope>";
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
            var wrong = new EligibilityInput(doctor, UUID.randomUUID(), input.member(), input.serviceCode(), input.serviceDate());
            assertThatThrownBy(() -> client.check(patient, wrong)).isInstanceOf(AppointmentException.class);
        } finally { server.stop(0); }
    }
    private static String tag(String n, String v) { return "<i:" + n + ">" + v + "</i:" + n + ">"; }
}
