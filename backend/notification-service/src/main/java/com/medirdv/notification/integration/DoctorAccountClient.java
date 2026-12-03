package com.medirdv.notification.integration;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
@Component
public class DoctorAccountClient {
 private final RestClient client; private final String secret;
 DoctorAccountClient(@Value("${notification.profile-url:http://localhost:8082}") String url, @Value("${notification.profile-secret:}") String secret) {
  this.secret = secret;
  var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build()); factory.setReadTimeout(Duration.ofSeconds(5));
  client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
 }
 public UUID account(UUID doctor) {
  if (secret.length() < 32) throw new IllegalStateException("Profile lookup is not configured");
  var result = client.get().uri("/api/v1/internal/doctors/{id}/account", doctor).header("Authorization", "Bearer " + secret).retrieve().body(Account.class);
  if (result == null || result.userId() == null) throw new IllegalStateException("Doctor account unavailable");
  return result.userId();
 }
 record Account(UUID userId) {}
}
