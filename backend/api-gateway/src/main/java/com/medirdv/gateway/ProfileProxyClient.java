package com.medirdv.gateway;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class ProfileProxyClient {
    private final RestClient client;
    ProfileProxyClient(@Value("${gateway.profile-url}") String baseUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }
    ResponseEntity<byte[]> forward(HttpMethod method, String authorization, byte[] body, String contentType) {
        var request = client.method(method).uri("/api/v1/patients/me").header(HttpHeaders.AUTHORIZATION, authorization);
        if (contentType != null) request.contentType(MediaType.parseMediaType(contentType));
        if (body != null && body.length > 0) request.body(body);
        return request.exchange((sent, response) -> {
            HttpHeaders headers = new HttpHeaders();
            if (response.getHeaders().getContentType() != null) headers.setContentType(response.getHeaders().getContentType());
            headers.setCacheControl(CacheControl.noStore());
            return new ResponseEntity<>(response.getBody().readAllBytes(), headers, response.getStatusCode());
        });
    }
}
