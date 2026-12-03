package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PatientIdentityTest {
    private HttpServer server;
    private PatientIdentity identity;
    private int status;
    private String body;
    private final AtomicInteger calls = new AtomicInteger();
    private final UUID patient = UUID.randomUUID();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/auth/me", exchange -> {
            calls.incrementAndGet();
            assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer test-token");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        identity = new PatientIdentity("http://127.0.0.1:" + server.getAddress().getPort());
        status = 200;
        body = "{\"userId\":\"" + patient + "\",\"roles\":[\"PATIENT\"],\"emailVerified\":true}";
    }

    @AfterEach void stop() { server.stop(0); }

    @Test void authenticatesPatientAndRejectsMissingToken() {
        assertThat(identity.requirePatient("Bearer test-token")).isEqualTo(patient);
        assertFailure(null, HttpStatus.UNAUTHORIZED);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test void rejectsWrongRoleAndExpiredSession() {
        body = "{\"userId\":\"" + patient + "\",\"roles\":[\"DOCTOR\"],\"emailVerified\":true}";
        assertFailure("Bearer test-token", HttpStatus.FORBIDDEN);
        status = 401;
        assertFailure("Bearer test-token", HttpStatus.UNAUTHORIZED);
    }

    @Test void failsClosedWhenAuthResponseIsInvalidOrUnavailable() {
        body = "{}";
        assertFailure("Bearer test-token", HttpStatus.SERVICE_UNAVAILABLE);
        status = 503;
        assertFailure("Bearer test-token", HttpStatus.SERVICE_UNAVAILABLE);
    }

    private void assertFailure(String token, HttpStatus expected) {
        assertThatThrownBy(() -> identity.requirePatient(token)).isInstanceOfSatisfying(AppointmentException.class,
                exception -> assertThat(exception.status()).isEqualTo(expected));
    }
}
