package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.PatientIdentity;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AppointmentActorTest {
    @Test void doctorUsesProfileIdAndFailsClosedIfProfileMissing() throws Exception {
        var doctorUser = UUID.randomUUID(); var profileId = UUID.randomUUID();
        var identity = mock(PatientIdentity.class);
        when(identity.authenticate("Bearer token")).thenReturn(new PatientIdentity.CurrentUser(doctorUser, List.of("DOCTOR"), true));
        var status = new java.util.concurrent.atomic.AtomicInteger(200);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/doctors/me", exchange -> {
            assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer token");
            var bytes = ("{\"doctorId\":\"" + profileId + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(status.get(), bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            var actors = new AppointmentActor(identity, "http://127.0.0.1:" + server.getAddress().getPort());
            assertThat(actors.require("Bearer token").id()).isEqualTo(profileId).isNotEqualTo(doctorUser);
            status.set(404);
            assertThatThrownBy(() -> actors.require("Bearer token")).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.FORBIDDEN));
            status.set(503);
            assertThatThrownBy(() -> actors.require("Bearer token")).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        } finally { server.stop(0); }
    }
}
