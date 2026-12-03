package com.medirdv.profile.integration;

import com.medirdv.profile.core.ProfileException;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;

class PatientIdentityTest {
    @Test
    void checksSessionAndRoleWithAuthAndFailsClosed() throws Exception {
        var status = new AtomicInteger(200);
        var body = new AtomicReference<>("{\"userId\":\"10000000-0000-0000-0000-000000000001\",\"email\":\"test@example.test\",\"roles\":[\"PATIENT\"],\"emailVerified\":true}");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/auth/me", exchange -> {
            assertEquals("Bearer test", exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            var identity = new PatientIdentity("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(UUID.fromString("10000000-0000-0000-0000-000000000001"), identity.requirePatient("Bearer test"));
            body.set("{\"userId\":\"10000000-0000-0000-0000-000000000001\",\"roles\":[\"DOCTOR\"],\"emailVerified\":true}");
            assertEquals(HttpStatus.FORBIDDEN, assertThrows(ProfileException.class, () -> identity.requirePatient("Bearer test")).status());
            assertEquals(UUID.fromString("10000000-0000-0000-0000-000000000001"), identity.requireDoctor("Bearer test"));
            status.set(401);
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ProfileException.class, () -> identity.requirePatient("Bearer test")).status());
            status.set(503);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ProfileException.class, () -> identity.requirePatient("Bearer test")).status());
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ProfileException.class, () -> identity.requirePatient(null)).status());
        } finally { server.stop(0); }
    }
}
