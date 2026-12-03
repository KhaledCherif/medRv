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
public class SchedulingProxyClient {
    private final RestClient client;
    private final URI baseUri;
    SchedulingProxyClient(@Value("${gateway.scheduling-url}") String url) {
        baseUri = URI.create(url);
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder().requestFactory(factory).build();
    }
    public ResponseEntity<byte[]> forward(HttpMethod method, String path, String query, String authorization, byte[] body, String contentType) {
        var request = client.method(method).uri(baseUri.resolve(path + (query == null ? "" : "?" + query)));
        if (authorization != null) request.header(HttpHeaders.AUTHORIZATION, authorization);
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
