package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.client.ProfileProxyClient;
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

@WebMvcTest(PatientProfileGatewayController.class)
@Import(ClientRateLimiter.class)
class PatientProfileGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    @MockBean ProfileProxyClient profile;
    private static final String PATH = "/api/v1/patients/me";

    @Test void forwardsPatchOnlyAfterCheckingSession() throws Exception {
        doReturn(ResponseEntity.ok(new byte[0])).when(auth).forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null);
        when(profile.forward(eq(HttpMethod.PATCH), eq("Bearer valid"), any(), any())).thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{}".getBytes()));
        mvc.perform(patch(PATH).header("Authorization", "Bearer valid").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"123\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/json"));
        var order = inOrder(auth, profile);
        order.verify(auth).forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null);
        order.verify(profile).forward(eq(HttpMethod.PATCH), eq("Bearer valid"), any(), any());
    }
    @Test void rejectsMissingAndRevokedSessionsAndOtherMethods() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer revoked", null, null)).thenReturn(ResponseEntity.status(401).body(new byte[0]));
        mvc.perform(get(PATH).header("Authorization", "Bearer revoked")).andExpect(status().isUnauthorized());
        mvc.perform(delete(PATH).header("Authorization", "Bearer revoked")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(profile);
    }
    @Test void failsClosedForUnavailableServices() throws Exception {
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get(PATH).header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
        verifyNoInteractions(profile);
        doReturn(ResponseEntity.ok(new byte[0])).when(auth).forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null);
        when(profile.forward(eq(HttpMethod.GET), any(), any(), any())).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get(PATH).header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("PROFILE_UNAVAILABLE"));
    }
}
