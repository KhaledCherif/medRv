package com.medirdv.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayHttpIntegrationTest {
    private static HttpServer auth;
    private static HttpServer backend;
    private static HttpServer scheduling;
    private static final AtomicBoolean active = new AtomicBoolean(true);
    private static final AtomicReference<String> forwarded = new AtomicReference<>();
    @LocalServerPort int port;
    @Autowired TestRestTemplate http;

    static void startAuth() throws Exception {
        auth = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        auth.createContext("/api/v1/auth/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            boolean authorized = "Bearer synthetic".equals(exchange.getRequestHeaders().getFirst("Authorization")) && active.get();
            int status = authorized ? (path.endsWith("/logout") ? 204 : 200) : 401;
            if (authorized && path.endsWith("/logout")) active.set(false);
            byte[] body = (authorized ? "{\"enabled\":false}" : "{\"code\":\"UNAUTHORIZED\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, status == 204 ? -1 : body.length);
            if (status != 204) exchange.getResponseBody().write(body);
            exchange.close();
        });
        auth.start();
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        if (auth == null) try { startAuth(); } catch (Exception ex) { throw new IllegalStateException(ex); }
        if (backend == null) try {
            backend = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            backend.createContext("/api/v1/", exchange -> {
                forwarded.set(exchange.getRequestURI() + "|" + exchange.getRequestHeaders().getFirst("Authorization")
                        + "|" + exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                boolean missing = exchange.getRequestURI().getPath().endsWith("/missing");
                byte[] body = (missing ? "{\"code\":\"PROFILE_NOT_FOUND\"}" : "{\"ok\":true}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.getResponseHeaders().set("Cache-Control", "public, max-age=3600");
                exchange.sendResponseHeaders(missing ? 404 : 200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            backend.start();
        } catch (Exception ex) { throw new IllegalStateException(ex); }
        if (scheduling == null) try {
            scheduling = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            scheduling.createContext("/api/v1/", exchange -> {
                forwarded.set(exchange.getRequestURI().toString());
                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("X-Test-Service", "scheduling");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            scheduling.start();
        } catch (Exception ex) { throw new IllegalStateException(ex); }
        registry.add("gateway.auth-url", () -> "http://127.0.0.1:" + auth.getAddress().getPort());
        registry.add("gateway.profile-url", () -> "http://127.0.0.1:" + backend.getAddress().getPort());
        registry.add("gateway.scheduling-url", () -> "http://127.0.0.1:" + scheduling.getAddress().getPort());
        registry.add("gateway.appointment-url", () -> "http://127.0.0.1:" + backend.getAddress().getPort());
        registry.add("gateway.notification-url", () -> "http://127.0.0.1:" + backend.getAddress().getPort());
    }
    @AfterAll static void stopAuth() { if (auth != null) auth.stop(0); if (backend != null) backend.stop(0); if (scheduling != null) scheduling.stop(0); }

    @Test void protectedRequestsFollowAuthSessionAndLogout() {
        active.set(true);
        var headers = new HttpHeaders(); headers.setBearerAuth("synthetic");
        var request = new HttpEntity<Void>(headers);
        String base = "http://127.0.0.1:" + port + "/api/v1/auth";
        assertThat(http.exchange(base + "/mfa/status", HttpMethod.GET, request, String.class).getStatusCode().value()).isEqualTo(200);
        assertThat(http.exchange(base + "/logout", HttpMethod.POST, request, String.class).getStatusCode().value()).isEqualTo(204);
        assertThat(http.exchange(base + "/mfa/status", HttpMethod.GET, request, String.class).getStatusCode().value()).isEqualTo(401);
    }

    @Test void publicSearchAndAvailabilityPreserveQuery() {
        String base = "http://127.0.0.1:" + port;
        var doctors = http.getForEntity(base + "/api/v1/doctors?specialty=cardiology", String.class);
        assertThat(doctors.getStatusCode().value()).isEqualTo(200);
        assertThat(doctors.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(forwarded.get()).startsWith("/api/v1/doctors?specialty=cardiology");
        var availability = http.getForEntity(base + "/api/v1/doctors/123/slots?from=2026-12-20", String.class);
        assertThat(availability.getStatusCode().value()).isEqualTo(200);
        assertThat(availability.getHeaders().getFirst("X-Test-Service")).isEqualTo("scheduling");
        assertThat(forwarded.get()).startsWith("/api/v1/doctors/123/slots?from=2026-12-20");
    }

    @Test void protectedBookingPassesTokenAndIdempotencyKey() {
        active.set(true);
        var headers = new HttpHeaders(); headers.setBearerAuth("synthetic"); headers.set("Idempotency-Key", "synthetic-key");
        var response = http.exchange("http://127.0.0.1:" + port + "/api/v1/appointments", HttpMethod.POST,
                new HttpEntity<>("{}", headers), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(forwarded.get()).isEqualTo("/api/v1/appointments|Bearer synthetic|synthetic-key");
    }

    @Test void blocksPrivateRoutesAndWrongMethods() {
        String base = "http://127.0.0.1:" + port;
        assertThat(http.getForEntity(base + "/api/v1/internal/users/123/verified-email", String.class).getStatusCode().value()).isEqualTo(404);
        assertThat(http.getForEntity(base + "/api/v1/auth/register", String.class).getStatusCode().value()).isEqualTo(405);
        assertThat(http.getForEntity(base + "/api/v1/doctors/me", String.class).getStatusCode().value()).isEqualTo(401);
    }

    @Test void preservesBackendErrorStatusAndBody() {
        var response = http.getForEntity("http://127.0.0.1:" + port + "/api/v1/doctors/missing", String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody()).contains("PROFILE_NOT_FOUND");
    }

    @Test void forwardsPatchToNotification() throws Exception {
        active.set(true);
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/notifications/123/read"))
                .header("Authorization", "Bearer synthetic")
                .method("PATCH", HttpRequest.BodyPublishers.noBody()).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwarded.get()).startsWith("/api/v1/notifications/123/read|Bearer synthetic");
    }

    @Test void forwardsProtectedProfileScheduleAndAppointmentRoutes() throws Exception {
        active.set(true);
        String[][] routes = {
                {"GET", "/api/v1/patients/me"}, {"PUT", "/api/v1/patients/me"},
                {"PATCH", "/api/v1/patients/me"}, {"GET", "/api/v1/doctors/me"},
                {"PUT", "/api/v1/doctors/me"}, {"GET", "/api/v1/schedules/me"},
                {"POST", "/api/v1/schedules"}, {"PUT", "/api/v1/schedules/123"},
                {"DELETE", "/api/v1/schedules/123"}, {"GET", "/api/v1/appointments/me"},
                {"GET", "/api/v1/appointments/123/declaration"}, {"POST", "/api/v1/appointments/123/confirm"},
                {"GET", "/api/v1/notifications/me"}
        };
        var client = HttpClient.newHttpClient();
        for (String[] route : routes) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + route[1]))
                    .header("Authorization", "Bearer synthetic")
                    .method(route[0], HttpRequest.BodyPublishers.noBody()).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(route[0] + " " + route[1]).isEqualTo(200);
        }
    }
}
