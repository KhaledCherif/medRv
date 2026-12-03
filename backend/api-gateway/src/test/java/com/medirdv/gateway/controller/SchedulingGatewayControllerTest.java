package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.SchedulingProxyClient;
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

@WebMvcTest(SchedulingGatewayController.class)
@Import(ClientRateLimiter.class)
class SchedulingGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    @MockBean SchedulingProxyClient scheduling;

    @Test void publicAvailabilityIsForwardedWithoutAuthentication() throws Exception {
        String path = "/api/v1/doctors/10000000-0000-0000-0000-000000000001/slots";
        when(scheduling.forward(eq(HttpMethod.GET), eq(path), any(), isNull(), isNull(), isNull())).thenReturn(ResponseEntity.ok("[]".getBytes()));
        mvc.perform(get(path + "?from=2030-01-01T09%3A00%3A00Z&to=2030-01-02T09%3A00%3A00Z")).andExpect(status().isOk());
        verify(scheduling).forward(eq(HttpMethod.GET), eq(path), contains("from="), isNull(), isNull(), isNull());
        verifyNoInteractions(auth);
    }
    @Test void protectsScheduleOperationsAndRestrictsMethods() throws Exception {
        mvc.perform(get("/api/v1/schedules/me")).andExpect(status().isUnauthorized());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer revoked", null, null)).thenReturn(ResponseEntity.status(401).body(new byte[0]));
        mvc.perform(post("/api/v1/schedules").header("Authorization", "Bearer revoked")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/schedules/me")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(scheduling);
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenReturn(ResponseEntity.ok(new byte[0]));
        when(scheduling.forward(eq(HttpMethod.PUT), eq("/api/v1/schedules/123"), isNull(), eq("Bearer valid"), any(), any())).thenReturn(ResponseEntity.ok(new byte[0]));
        mvc.perform(put("/api/v1/schedules/123").header("Authorization", "Bearer valid").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
    }
    @Test void failsClosedIfAuthOrSchedulingIsUnavailable() throws Exception {
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/schedules/me").header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
        verifyNoInteractions(scheduling);
        when(scheduling.forward(eq(HttpMethod.GET), anyString(), any(), any(), any(), any())).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/doctors/123/slots")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SCHEDULING_UNAVAILABLE"));
    }
}
