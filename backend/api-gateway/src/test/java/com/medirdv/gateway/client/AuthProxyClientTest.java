package com.medirdv.gateway.client;

import static org.assertj.core.api.Assertions.assertThat;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class AuthProxyClientTest {
    @Test void forwardsMethodBodyAuthorizationAndResponseStatus() throws Exception {
        var auth = new AtomicReference<String>();
        var payload = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/auth/logout", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            payload.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            byte[] body = "{\"code\":\"UNAUTHORIZED\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(401, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try {
            var client = new AuthProxyClient("http://127.0.0.1:" + server.getAddress().getPort());
            var response = client.forward(HttpMethod.POST, "/api/v1/auth/logout", "Bearer synthetic", "{}".getBytes(StandardCharsets.UTF_8), "application/json");
            assertThat(auth.get()).isEqualTo("Bearer synthetic"); assertThat(payload.get()).isEqualTo("{}");
            assertThat(response.getStatusCode().value()).isEqualTo(401);
            assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
            assertThat(new String(response.getBody(), StandardCharsets.UTF_8)).contains("UNAUTHORIZED");
        } finally { server.stop(0); }
    }
}
