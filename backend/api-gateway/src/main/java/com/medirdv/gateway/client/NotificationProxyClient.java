package com.medirdv.gateway.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationProxyClient {
    private final RestClient client;
    private final URI baseUri;
    NotificationProxyClient(@Value("${gateway.notification-url:http://localhost:8085}") String url) {
        baseUri = URI.create(url);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        client = RestClient.builder().requestFactory(factory).build();
    }
    public ResponseEntity<byte[]> forward(HttpMethod method, String path, String query, String authorization, String key, byte[] body, String contentType) {
        var request = client.method(method).uri(baseUri.resolve(path + (query == null ? "" : "?" + query)));
        if (authorization != null) request.header(HttpHeaders.AUTHORIZATION, authorization);
        if (key != null) request.header("Idempotency-Key", key);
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
