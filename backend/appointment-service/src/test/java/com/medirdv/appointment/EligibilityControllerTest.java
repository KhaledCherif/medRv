package com.medirdv.appointment;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class EligibilityControllerTest {
    @Test void checksIdentityAndSlotBeforeCallingInsurance() throws Exception {
        var identity = mock(PatientIdentity.class); var slots = mock(SlotContext.class); var insurance = mock(InsuranceEligibilityClient.class);
        var mvc = MockMvcBuilders.standaloneSetup(new EligibilityController(identity, slots, insurance, mock(BookingService.class))).build();
        UUID patient = UUID.randomUUID(), doctor = UUID.randomUUID(), slot = UUID.randomUUID();
        String body = "{\"doctorId\":\"" + doctor + "\",\"slotId\":\"" + slot + "\",\"member\":{\"memberNumber\":\"test\",\"givenName\":\"Test\",\"familyName\":\"Patient\"},\"serviceCode\":\"consultation\",\"serviceDate\":\"2026-12-11\"}";
        when(identity.requirePatient("Bearer token")).thenReturn(patient);
        when(insurance.check(eq(patient), any())).thenReturn(new InsuranceEligibilityClient.Result(UUID.randomUUID(), doctor, slot, "NOT_COVERED", Instant.parse("2026-12-01T10:00:00Z"), true, null, null));
        mvc.perform(post("/api/v1/appointments/eligibility-checks").header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andExpect(jsonPath("$.outcome").value("NOT_COVERED"));
        var order = inOrder(identity, slots, insurance); order.verify(identity).requirePatient("Bearer token"); order.verify(slots).validate(eq(doctor), eq(slot), any()); order.verify(insurance).check(eq(patient), any());
        doThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Unavailable.")).when(slots).validate(any(), any(), any());
        mvc.perform(post("/api/v1/appointments/eligibility-checks").header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isServiceUnavailable());
        verify(insurance, times(1)).check(any(), any());
        mvc.perform(post("/api/v1/appointments/eligibility-checks").header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
