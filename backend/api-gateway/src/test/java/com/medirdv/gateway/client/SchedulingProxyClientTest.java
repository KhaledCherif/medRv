package com.medirdv.gateway.client;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import static org.junit.jupiter.api.Assertions.*;

class SchedulingProxyClientTest {
    @Test void forwardsEncodedQueryAndStatus() throws Exception {
        var query = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/doctors/123/slots", exchange -> {
            query.set(exchange.getRequestURI().getRawQuery());
            byte[] body = "[]".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try {
            var client = new SchedulingProxyClient("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(200, client.forward(HttpMethod.GET, "/api/v1/doctors/123/slots", "from=2030-01-01T09%3A00%3A00Z", null, null, null).getStatusCode().value());
            assertEquals("from=2030-01-01T09%3A00%3A00Z", query.get());
        } finally { server.stop(0); }
    }
}
