package com.medirdv.gateway.security;

import com.medirdv.gateway.client.AuthProxyClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.client.ResourceAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class GatewayAccessFilterTest {
    @Test
    void rateLimitsRequestsFromOneClient() throws Exception {
        var filter = new GatewayAccessFilter(new ClientRateLimiter(), mock(AuthProxyClient.class));
        for (int i = 0; i < 61; i++) {
            var request = new MockHttpServletRequest("POST", "/api/v1/auth/register");
            request.setRemoteAddr("192.0.2.12");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(i < 60 ? 200 : 429);
        }
    }

    @Test
    void rejectsRevokedSessionsAndFailsClosedWhenAuthIsUnavailable() throws Exception {
        var auth = mock(AuthProxyClient.class);
        var filter = new GatewayAccessFilter(new ClientRateLimiter(), auth);
        var request = new MockHttpServletRequest("GET", "/api/v1/schedules/me");
        request.addHeader("Authorization", "Bearer synthetic");
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer synthetic", null, null))
                .thenReturn(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new byte[0]))
                .thenThrow(new ResourceAccessException("synthetic failure"));
        var revoked = new MockHttpServletResponse();
        filter.doFilter(request, revoked, new MockFilterChain());
        assertThat(revoked.getStatus()).isEqualTo(401);
        assertThat(revoked.getContentAsString()).contains("UNAUTHORIZED");
        var unavailable = new MockHttpServletResponse();
        filter.doFilter(request, unavailable, new MockFilterChain());
        assertThat(unavailable.getStatus()).isEqualTo(503);
        assertThat(unavailable.getContentAsString()).contains("AUTH_UNAVAILABLE");
    }
}
