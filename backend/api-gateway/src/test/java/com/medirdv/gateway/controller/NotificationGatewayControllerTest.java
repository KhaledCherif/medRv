package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.NotificationProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(NotificationGatewayController.class)
@Import(ClientRateLimiter.class)
class NotificationGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    @MockBean NotificationProxyClient notifications;
    @Test void authenticatesAndForwardsListAndRead() throws Exception {
        mvc.perform(get("/api/v1/notifications/me")).andExpect(status().isUnauthorized());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenReturn(ResponseEntity.ok(new byte[0]));
        when(notifications.forward(any(), anyString(), any(), any(), any(), any(), any())).thenReturn(ResponseEntity.ok(new byte[0]));
        mvc.perform(get("/api/v1/notifications/me?page=1&size=10").header("Authorization", "Bearer valid")).andExpect(status().isOk());
        verify(notifications).forward(eq(HttpMethod.GET), eq("/api/v1/notifications/me"), eq("page=1&size=10"), eq("Bearer valid"), isNull(), any(), any());
        mvc.perform(patch("/api/v1/notifications/abc/read").header("Authorization", "Bearer valid")).andExpect(status().isOk());
        verify(notifications).forward(eq(HttpMethod.PATCH), eq("/api/v1/notifications/abc/read"), isNull(), eq("Bearer valid"), isNull(), any(), any());
        mvc.perform(delete("/api/v1/notifications/abc/read").header("Authorization", "Bearer valid")).andExpect(status().isMethodNotAllowed());
    }
    @Test void failsClosedWhenDependenciesFail() throws Exception {
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/notifications/me").header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
        verifyNoInteractions(notifications);
        doReturn(ResponseEntity.ok(new byte[0])).when(auth).forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null);
        when(notifications.forward(any(), anyString(), any(), any(), any(), any(), any())).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/notifications/me").header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("NOTIFICATION_UNAVAILABLE"));
    }
}
