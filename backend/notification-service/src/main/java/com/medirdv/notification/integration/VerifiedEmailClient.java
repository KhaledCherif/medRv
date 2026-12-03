package com.medirdv.notification.integration;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
@Component
public class VerifiedEmailClient {
 private final RestClient client; private final String secret;
 VerifiedEmailClient(@Value("${notification.auth-url}") String url, @Value("${notification.auth-secret:}") String secret) {
  this.secret=secret;
  var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build()); factory.setReadTimeout(Duration.ofSeconds(5));
  client=RestClient.builder().baseUrl(url).requestFactory(factory).build();
 }
 public String email(UUID user) {
  if (secret.length() < 32) throw new IllegalStateException("Email lookup not configured");
  var result=client.get().uri("/api/v1/internal/users/{id}/verified-email",user).header("Authorization","Bearer " + secret).retrieve().body(VerifiedEmail.class);
  if (result == null || result.email() == null || result.email().isBlank()) throw new IllegalStateException("Verified email unavailable");
  return result.email();
 }
 record VerifiedEmail(String email) { @Override public String toString() { return "VerifiedEmail[REDACTED]"; } }
}
