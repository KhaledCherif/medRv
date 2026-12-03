package com.medirdv.scheduling.integration;

import com.medirdv.scheduling.core.ScheduleException;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;

class DoctorIdentityTest {
    @Test void resolvesProfileIdAndFailsClosed() throws Exception {
        var status = new AtomicInteger(200);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/doctors/me", exchange -> {
            byte[] body = "{\"doctorId\":\"20000000-0000-0000-0000-000000000001\",\"displayName\":\"Synthetic\",\"specialties\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try {
            var identity = new DoctorIdentity("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(UUID.fromString("20000000-0000-0000-0000-000000000001"), identity.requireDoctor("Bearer synthetic"));
            status.set(401); assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ScheduleException.class, () -> identity.requireDoctor("Bearer synthetic")).status());
            status.set(403); assertEquals(HttpStatus.FORBIDDEN, assertThrows(ScheduleException.class, () -> identity.requireDoctor("Bearer synthetic")).status());
            status.set(404); assertEquals("PROFILE_REQUIRED", assertThrows(ScheduleException.class, () -> identity.requireDoctor("Bearer synthetic")).code());
            status.set(503); assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ScheduleException.class, () -> identity.requireDoctor("Bearer synthetic")).status());
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ScheduleException.class, () -> identity.requireDoctor(null)).status());
        } finally { server.stop(0); }
    }
}
