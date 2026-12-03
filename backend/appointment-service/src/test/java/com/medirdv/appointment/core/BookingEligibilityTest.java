package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.SlotContext;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BookingEligibilityTest {
    @Test void verifiesContextExpiryAndPatientDecisionBeforeSlotLookup() {
        var insurance = mock(InsuranceEligibilityClient.class); var slots = mock(SlotContext.class);
        var now = Instant.parse("2026-12-01T10:00:00Z");
        var service = new BookingEligibility(insurance, slots, Clock.fixed(now, ZoneOffset.UTC));
        var patient = UUID.randomUUID(); var doctor = UUID.randomUUID(); var slot = UUID.randomUUID(); var id = UUID.randomUUID();
        var date = LocalDate.parse("2026-12-11");
        var check = new InsuranceEligibilityClient.SavedCheck(id, doctor, slot, "NOT_COVERED", now, true, now.plusSeconds(60), null, "consultation", date);
        when(insurance.read(patient, id)).thenReturn(check);
        assertFailure(() -> service.verify(patient, doctor, slot, id, null), HttpStatus.UNPROCESSABLE_ENTITY);
        verifyNoInteractions(slots);
        assertThat(service.verify(patient, doctor, slot, id, true)).isEqualTo(check);
        verify(slots).validate(doctor, slot, date);
        assertFailure(() -> service.verify(patient, UUID.randomUUID(), slot, id, true), HttpStatus.CONFLICT);
        when(insurance.read(patient, id)).thenReturn(new InsuranceEligibilityClient.SavedCheck(id, doctor, slot, "COVERED", now, false, now, null, "consultation", date));
        assertFailure(() -> service.verify(patient, doctor, slot, id, null), HttpStatus.CONFLICT);
        when(insurance.read(patient, id)).thenReturn(new InsuranceEligibilityClient.SavedCheck(id, doctor, slot, "COVERED", now, false, now.plusSeconds(60), null, "consultation", date));
        assertFailure(() -> service.verify(patient, doctor, slot, id, true), HttpStatus.BAD_REQUEST);
        service.verify(patient, doctor, slot, id, null);
    }
    private void assertFailure(Runnable action, HttpStatus status) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(status));
    }
}
