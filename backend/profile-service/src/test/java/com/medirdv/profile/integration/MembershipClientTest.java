package com.medirdv.profile.integration;

import com.medirdv.profile.core.ProfileException;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MembershipClientTest {
    @Test void mapsSoapResultsAndFailsClosed() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> status = new AtomicReference<>("ACTIVE");
        server.createContext("/soap/insurance/v1", exchange -> {
            assertEquals("12345678901234567890123456789012", exchange.getRequestHeaders().getFirst("X-Service-Secret"));
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(request.contains("a&amp;b"));
            String xml = "<s:Envelope xmlns:s='http://schemas.xmlsoap.org/soap/envelope/' xmlns:i='urn:medirdv:insurance-service:v1'><s:Body><i:CheckMembershipResponse><i:status>" + status.get() + "</i:status></i:CheckMembershipResponse></s:Body></s:Envelope>";
            byte[] bytes = xml.getBytes(StandardCharsets.UTF_8); exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            MembershipClient client = new MembershipClient("http://127.0.0.1:" + server.getAddress().getPort() + "/soap/insurance/v1", "12345678901234567890123456789012");
            UUID patient = UUID.randomUUID(); client.verify(patient, "a&b");
            status.set("INACTIVE"); assertEquals("MEMBERSHIP_INACTIVE", assertThrows(ProfileException.class, () -> client.verify(patient, "a&b")).code());
            status.set("NOT_FOUND"); assertEquals("MEMBERSHIP_NOT_FOUND", assertThrows(ProfileException.class, () -> client.verify(patient, "a&b")).code());
            status.set("UNKNOWN"); assertEquals("MEMBERSHIP_VERIFICATION_UNAVAILABLE", assertThrows(ProfileException.class, () -> client.verify(patient, "a&b")).code());
        } finally { server.stop(0); }
    }
}
