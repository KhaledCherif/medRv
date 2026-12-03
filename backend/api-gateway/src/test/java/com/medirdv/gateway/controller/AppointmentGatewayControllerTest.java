package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.AppointmentProxyClient;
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

@WebMvcTest(AppointmentGatewayController.class)
@Import(ClientRateLimiter.class)
class AppointmentGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    @MockBean AppointmentProxyClient appointments;

    @Test void requiresAuthenticationAndForwardsIdempotencyKey() throws Exception {
        mvc.perform(post("/api/v1/appointments")).andExpect(status().isUnauthorized());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenReturn(ResponseEntity.ok(new byte[0]));
        when(appointments.forward(eq(HttpMethod.POST), eq("/api/v1/appointments"), isNull(), eq("Bearer valid"), eq("key-1"), any(), any())).thenReturn(ResponseEntity.status(201).body(new byte[0]));
        mvc.perform(post("/api/v1/appointments").header("Authorization", "Bearer valid").header("Idempotency-Key", "key-1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isCreated());
        verify(appointments).forward(eq(HttpMethod.POST), eq("/api/v1/appointments"), isNull(), eq("Bearer valid"), eq("key-1"), any(), any());
    }
    @Test void rejectsUnreviewedOperationsAndHandlesDependencyFailure() throws Exception {
        mvc.perform(delete("/api/v1/appointments/123")).andExpect(status().isMethodNotAllowed());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenReturn(ResponseEntity.ok(new byte[0]));
        when(appointments.forward(eq(HttpMethod.GET), anyString(), any(), any(), any(), any(), any())).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/appointments/me").header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("APPOINTMENT_UNAVAILABLE"));
    }
}
