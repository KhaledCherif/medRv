package com.medirdv.gateway.client;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import static org.junit.jupiter.api.Assertions.*;

class ProfileProxyClientTest {
    @Test void forwardsEncodedQueryToProfile() throws Exception {
        var seen = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/doctors", exchange -> {
            seen.set(exchange.getRequestURI().getRawQuery());
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var client = new ProfileProxyClient("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(200, client.forward(HttpMethod.GET, "/api/v1/doctors", "q=Dr%20Alice&page=0", null, null, null).getStatusCode().value());
            assertEquals("q=Dr%20Alice&page=0", seen.get());
        } finally { server.stop(0); }
    }
}
