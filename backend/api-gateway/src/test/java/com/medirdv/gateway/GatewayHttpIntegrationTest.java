package com.medirdv.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private static final AtomicBoolean active = new AtomicBoolean(true);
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
        registry.add("gateway.auth-url", () -> "http://127.0.0.1:" + auth.getAddress().getPort());
    }
    @AfterAll static void stopAuth() { if (auth != null) auth.stop(0); }

    @Test void protectedRequestsFollowAuthSessionAndLogout() {
        active.set(true);
        var headers = new HttpHeaders(); headers.setBearerAuth("synthetic");
        var request = new HttpEntity<Void>(headers);
        String base = "http://127.0.0.1:" + port + "/api/v1/auth";
        assertThat(http.exchange(base + "/mfa/status", HttpMethod.GET, request, String.class).getStatusCode().value()).isEqualTo(200);
        assertThat(http.exchange(base + "/logout", HttpMethod.POST, request, String.class).getStatusCode().value()).isEqualTo(204);
        assertThat(http.exchange(base + "/mfa/status", HttpMethod.GET, request, String.class).getStatusCode().value()).isEqualTo(401);
    }
}
