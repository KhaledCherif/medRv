package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.SlotContext;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "appointment.booking-recovery-delay-ms=3600000")
class BookingServiceTest {
    @Autowired BookingService bookings;
    @Autowired JdbcTemplate jdbc;
    @MockBean BookingEligibility eligibility;
    @MockBean SlotContext slots;
    UUID patient, doctor, slot, check;
    BookingService.Input input;

    @BeforeEach void setup() {
        jdbc.update("DELETE FROM appointment_event_outbox"); jdbc.update("DELETE FROM booking_attempts"); jdbc.update("DELETE FROM appointments");
        patient = UUID.randomUUID(); doctor = UUID.randomUUID(); slot = UUID.randomUUID(); check = UUID.randomUUID();
        input = new BookingService.Input(doctor, slot, check, null, null);
        when(eligibility.verify(patient, doctor, slot, check, null)).thenReturn(saved(Instant.now().plusSeconds(600)));
    }
    @Test void createsOnceAndRejectsDifferentPayloadWithSameKey() {
        when(slots.reserve(eq(slot), any(), eq(patient), eq(false))).thenReturn(new SlotContext.Reservation(true, Instant.now().plusSeconds(3600)));
        var first = bookings.request(patient, "key", input);
        var retry = bookings.request(patient, "key", input);
        assertThat(retry.appointmentId()).isEqualTo(first.appointmentId());
        assertThat(first.status()).isEqualTo("PENDING_CONFIRMATION");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointments", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointment_event_outbox WHERE published_at IS NULL", Integer.class)).isEqualTo(1);
        verify(slots, times(1)).reserve(eq(slot), any(), eq(patient), eq(false));
        assertFailure(() -> bookings.request(patient, "key", new BookingService.Input(doctor, UUID.randomUUID(), check, null, null)), HttpStatus.CONFLICT);
    }
    @Test void retriesAfterAmbiguousReservationAndRecoversExpiredAttempt() {
        when(slots.reserve(eq(slot), any(), eq(patient), eq(false)))
            .thenThrow(new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Unavailable"))
            .thenReturn(new SlotContext.Reservation(true, Instant.now().plusSeconds(3600)));
        assertFailure(() -> bookings.request(patient, "retry", input), HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(jdbc.queryForObject("SELECT state FROM booking_attempts WHERE idempotency_key='retry'", String.class)).isEqualTo("PREPARED");
        assertThat(bookings.request(patient, "retry", input).status()).isEqualTo("PENDING_CONFIRMATION");
        var otherSlot = UUID.randomUUID(); var otherCheck = UUID.randomUUID();
        var expiredInput = new BookingService.Input(doctor, otherSlot, otherCheck, null, null);
        when(eligibility.verify(patient, doctor, otherSlot, otherCheck, null)).thenReturn(new InsuranceEligibilityClient.SavedCheck(otherCheck, doctor, otherSlot, "COVERED", Instant.now(), false, Instant.now().minusSeconds(1), null, "consultation", LocalDate.now()));
        when(slots.reserve(eq(otherSlot), any(), eq(patient), eq(true))).thenReturn(new SlotContext.Reservation(true, Instant.now().plusSeconds(3600)));
        assertFailure(() -> bookings.request(patient, "expired", expiredInput), HttpStatus.CONFLICT);
        verify(slots).release(eq(otherSlot), any());
        assertThat(jdbc.queryForObject("SELECT state FROM booking_attempts WHERE idempotency_key='expired'", String.class)).isEqualTo("EXPIRED");
    }
    @Test void slotConflictCreatesNoAppointment() {
        when(slots.reserve(eq(slot), any(), eq(patient), eq(false))).thenReturn(new SlotContext.Reservation(false, null));
        assertFailure(() -> bookings.request(patient, "conflict", input), HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointments", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointment_event_outbox", Integer.class)).isZero();
    }
    @Test void uninsuredBookingValidatesTheSlotAndDoesNotCallInsurance() {
        var start = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        var uninsured = new BookingService.Input(doctor, slot, null, null, start);
        when(slots.reserve(eq(slot), any(), eq(patient), eq(false))).thenReturn(new SlotContext.Reservation(true, start));
        var first = bookings.request(patient, "without-insurance", uninsured);
        assertThat(first.eligibilityCheckId()).isNull();
        assertThat(bookings.request(patient, "without-insurance", uninsured).appointmentId()).isEqualTo(first.appointmentId());
        verify(slots).validateUninsured(doctor, slot, start);
        verifyNoInteractions(eligibility);
        assertFailure(() -> bookings.request(patient, "without-insurance", new BookingService.Input(doctor, slot, null, null, start.plusSeconds(1))), HttpStatus.CONFLICT);
    }
    @Test void concurrentRequestsWithSameKeyCreateOneAppointment() throws Exception {
        var gate = new java.util.concurrent.CyclicBarrier(2);
        when(eligibility.verify(patient, doctor, slot, check, null)).thenAnswer(invocation -> { gate.await(); return saved(Instant.now().plusSeconds(600)); });
        when(slots.reserve(eq(slot), any(), eq(patient), eq(false))).thenReturn(new SlotContext.Reservation(true, Instant.now().plusSeconds(3600)));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> bookings.request(patient, "concurrent", input));
            var second = pool.submit(() -> bookings.request(patient, "concurrent", input));
            assertThat(first.get(10, java.util.concurrent.TimeUnit.SECONDS).appointmentId()).isEqualTo(second.get(10, java.util.concurrent.TimeUnit.SECONDS).appointmentId());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointments", Integer.class)).isEqualTo(1);
            verify(slots, times(1)).reserve(eq(slot), any(), eq(patient), eq(false));
        } finally { pool.shutdownNow(); }
    }
    private InsuranceEligibilityClient.SavedCheck saved(Instant expiry) { return new InsuranceEligibilityClient.SavedCheck(check, doctor, slot, "COVERED", Instant.now(), false, expiry, null, "consultation", LocalDate.now()); }
    private void assertFailure(Runnable action, HttpStatus expected) { assertThatThrownBy(action::run).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(expected)); }
}
