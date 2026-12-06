package com.medirdv.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "gateway.profile-url=http://127.0.0.1:1")
class GatewayUnavailableIntegrationTest {
    @LocalServerPort int port;
    @Autowired TestRestTemplate http;

    @Test
    void returnsContractErrorWhenProfileIsUnavailable() {
        var response = http.getForEntity("http://127.0.0.1:" + port + "/api/v1/doctors", String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).contains("PROFILE_UNAVAILABLE");
    }
}
