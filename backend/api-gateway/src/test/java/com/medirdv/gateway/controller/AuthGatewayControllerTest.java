package com.medirdv.gateway.controller;

import com.medirdv.gateway.client.AuthProxyClient;
import com.medirdv.gateway.security.ClientRateLimiter;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

@WebMvcTest(AuthGatewayController.class)
@Import(ClientRateLimiter.class)
class AuthGatewayControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthProxyClient auth;
    private static final String ME = "/api/v1/auth/me";
    private static final String STATUS = "/api/v1/auth/mfa/status";

    @Test void forwardsPublicContractPathAndResponse() throws Exception {
        String path = "/api/v1/auth/verify-email";
        when(auth.forward(eq(HttpMethod.POST), eq(path), isNull(), any(), startsWith("application/json")))
                .thenReturn(ResponseEntity.status(HttpStatus.OK).body(new byte[0]));
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"synthetic\"}"))
                .andExpect(status().isOk());
        verify(auth).forward(eq(HttpMethod.POST), eq(path), isNull(), any(), startsWith("application/json"));
    }

    @Test void rejectsMissingOrRevokedSessionsBeforeProtectedRequest() throws Exception {
        mvc.perform(get(STATUS)).andExpect(status().isUnauthorized());
        when(auth.forward(eq(HttpMethod.GET), eq(ME), eq("Bearer revoked"), isNull(), isNull()))
                .thenReturn(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new byte[0]));
        mvc.perform(get(STATUS).header("Authorization", "Bearer revoked")).andExpect(status().isUnauthorized());
        verify(auth, never()).forward(eq(HttpMethod.GET), eq(STATUS), any(), any(), any());
    }

    @Test void checksLiveSessionBeforeForwardingProtectedRequest() throws Exception {
        when(auth.forward(eq(HttpMethod.GET), eq(ME), eq("Bearer valid"), isNull(), isNull()))
                .thenReturn(ResponseEntity.ok(new byte[0]));
        when(auth.forward(eq(HttpMethod.GET), eq(STATUS), eq("Bearer valid"), isNull(), isNull()))
                .thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"enabled\":false}".getBytes(StandardCharsets.UTF_8)));
        mvc.perform(get(STATUS).header("Authorization", "Bearer valid")).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        var order = inOrder(auth); order.verify(auth).forward(HttpMethod.GET, ME, "Bearer valid", null, null);
        order.verify(auth).forward(HttpMethod.GET, STATUS, "Bearer valid", null, null);
    }

    @Test void failsClosedWhenAuthIsUnavailable() throws Exception {
        when(auth.forward(eq(HttpMethod.GET), eq(ME), eq("Bearer valid"), isNull(), isNull()))
                .thenThrow(new ResourceAccessException("synthetic failure"));
        mvc.perform(get(STATUS).header("Authorization", "Bearer valid")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
        verify(auth, never()).forward(eq(HttpMethod.GET), eq(STATUS), any(), any(), any());
    }

    @Test void doesNotProxyUndeclaredPathsOrMethods() throws Exception {
        mvc.perform(get("/api/v1/auth/not-a-route")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/auth/register")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(auth);
    }

    @Test void rateLimitsClientRequests() throws Exception {
        String path = "/api/v1/auth/register";
        when(auth.forward(eq(HttpMethod.POST), eq(path), isNull(), any(), startsWith("application/json")))
                .thenReturn(ResponseEntity.status(HttpStatus.ACCEPTED).body(new byte[0]));
        for (int i = 0; i < 61; i++) {
            var call = mvc.perform(post(path).with(req -> { req.setRemoteAddr("192.0.2.70"); return req; })
                    .contentType(MediaType.APPLICATION_JSON).content("{}"));
            if (i < 60) call.andExpect(status().isAccepted()); else call.andExpect(status().isTooManyRequests());
        }
        verify(auth, times(60)).forward(eq(HttpMethod.POST), eq(path), isNull(), any(), startsWith("application/json"));
    }
}
