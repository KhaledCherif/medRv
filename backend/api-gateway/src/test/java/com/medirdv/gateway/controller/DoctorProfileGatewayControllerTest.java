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

@WebMvcTest(DoctorProfileGatewayController.class)
@Import(ClientRateLimiter.class)
class DoctorProfileGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    @MockBean ProfileProxyClient profile;
    @Test void forwardsPublicSearchAndQueryWithoutAuth() throws Exception {
        when(profile.forward(eq(HttpMethod.GET), eq("/api/v1/doctors"), any(), isNull(), isNull(), isNull())).thenReturn(ResponseEntity.ok("{}".getBytes()));
        mvc.perform(get("/api/v1/doctors?q=alice&page=1")).andExpect(status().isOk());
        verify(profile).forward(HttpMethod.GET, "/api/v1/doctors", "q=alice&page=1", null, null, null);
        verifyNoInteractions(auth);
    }
    @Test void protectsOwnProfileAndPreservesMethods() throws Exception {
        mvc.perform(get("/api/v1/doctors/me")).andExpect(status().isUnauthorized());
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer revoked", null, null)).thenReturn(ResponseEntity.status(401).body(new byte[0]));
        mvc.perform(get("/api/v1/doctors/me").header("Authorization", "Bearer revoked")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/doctors/123")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(profile);
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenReturn(ResponseEntity.ok(new byte[0]));
        when(profile.forward(eq(HttpMethod.PUT), eq("/api/v1/doctors/me"), isNull(), eq("Bearer valid"), any(), any())).thenReturn(ResponseEntity.ok(new byte[0]));
        mvc.perform(put("/api/v1/doctors/me").header("Authorization", "Bearer valid").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
    }
    @Test void failsClosedWhenAuthOrProfileIsUnavailable() throws Exception {
        when(auth.forward(HttpMethod.GET, "/api/v1/auth/me", "Bearer valid", null, null)).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/doctors/me").header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
        when(profile.forward(eq(HttpMethod.GET), eq("/api/v1/specialties"), isNull(), isNull(), isNull(), isNull())).thenThrow(new ResourceAccessException("offline"));
        mvc.perform(get("/api/v1/specialties")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("PROFILE_UNAVAILABLE"));
    }
}
