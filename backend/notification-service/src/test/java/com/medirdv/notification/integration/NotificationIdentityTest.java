package com.medirdv.notification.integration;
import com.medirdv.notification.core.NotificationException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;
class NotificationIdentityTest {
 @Test void validatesWithAuthAndFailsClosed() throws Exception {
  var status = new AtomicInteger(200);
  var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
  server.createContext("/api/v1/auth/me", exchange -> {
   assertEquals("Bearer test", exchange.getRequestHeaders().getFirst("Authorization"));
   byte[] body = "{\"userId\":\"10000000-0000-0000-0000-000000000001\",\"roles\":[\"DOCTOR\"],\"emailVerified\":true}".getBytes(StandardCharsets.UTF_8);
   exchange.getResponseHeaders().add("Content-Type", "application/json"); exchange.sendResponseHeaders(status.get(), body.length); exchange.getResponseBody().write(body); exchange.close();
  });
  server.start();
  try {
   var identity = new NotificationIdentity("http://127.0.0.1:" + server.getAddress().getPort());
   assertNotNull(identity.requireUser("Bearer test"));
   status.set(401); assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(NotificationException.class, () -> identity.requireUser("Bearer test")).status());
   status.set(503); assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(NotificationException.class, () -> identity.requireUser("Bearer test")).status());
   assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(NotificationException.class, () -> identity.requireUser(null)).status());
  } finally { server.stop(0); }
 }
}
