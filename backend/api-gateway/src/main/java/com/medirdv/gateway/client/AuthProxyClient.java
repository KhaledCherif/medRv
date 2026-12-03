package com.medirdv.gateway.client;

import java.time.Duration;
import java.net.http.HttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AuthProxyClient {
    private final RestClient client;
    AuthProxyClient(@Value("${gateway.auth-url}") String baseUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public ResponseEntity<byte[]> forward(HttpMethod method, String path, String authorization, byte[] body, String contentType) {
        var request = client.method(method).uri(path);
        if (authorization != null) request.header(HttpHeaders.AUTHORIZATION, authorization);
        if (contentType != null) request.contentType(MediaType.parseMediaType(contentType));
        if (body != null && body.length > 0) request.body(body);
        return request.exchange((sent, response) -> {
            HttpHeaders headers = new HttpHeaders();
            if (response.getHeaders().getContentType() != null) headers.setContentType(response.getHeaders().getContentType());
            if (response.getHeaders().getCacheControl() != null) headers.setCacheControl(response.getHeaders().getCacheControl());
            return new ResponseEntity<>(response.getBody().readAllBytes(), headers, response.getStatusCode());
        });
    }
}
