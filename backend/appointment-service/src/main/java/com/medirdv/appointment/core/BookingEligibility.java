package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.SlotContext;

import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
class BookingEligibility {
    private final InsuranceEligibilityClient insurance;
    private final SlotContext slots;
    private final Clock clock;

    @Autowired BookingEligibility(InsuranceEligibilityClient insurance, SlotContext slots) { this(insurance, slots, Clock.systemUTC()); }
    BookingEligibility(InsuranceEligibilityClient insurance, SlotContext slots, Clock clock) { this.insurance = insurance; this.slots = slots; this.clock = clock; }

    InsuranceEligibilityClient.SavedCheck verify(UUID patient, UUID doctor, UUID slot, UUID checkId, Boolean proceed) {
        var check = insurance.read(patient, checkId);
        if (!check.doctorId().equals(doctor) || !check.slotId().equals(slot) || check.expiresAt() == null || !check.expiresAt().isAfter(clock.instant()) || check.serviceCode().isBlank())
            throw new AppointmentException(HttpStatus.CONFLICT, "ELIGIBILITY_INVALID", "Eligibility check is invalid or expired.");
        if (check.decisionRequired() && !Boolean.TRUE.equals(proceed))
            throw new AppointmentException(HttpStatus.UNPROCESSABLE_ENTITY, "PROCEED_REQUIRED", "Consent to proceed is required.");
        if (!check.decisionRequired() && proceed != null)
            throw new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Proceed decision is not applicable.");
        try { slots.validate(doctor, slot, check.serviceDate()); }
        catch (AppointmentException ex) {
            if (ex.code().equals("INVALID_SLOT_CONTEXT")) throw new AppointmentException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE", "Slot is unavailable or does not match eligibility.");
            throw ex;
        }
        return check;
    }
}
