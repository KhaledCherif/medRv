package com.medirdv.appointment.api;

import com.medirdv.appointment.integration.PatientIdentity;
import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.SlotContext;

import com.medirdv.appointment.core.AppointmentException;
import com.medirdv.appointment.core.BookingService;
import com.medirdv.appointment.core.EligibilityInput;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class EligibilityController {
    private final PatientIdentity identity;
    private final SlotContext slots;
    private final InsuranceEligibilityClient insurance;
    private final BookingService booking;

    EligibilityController(PatientIdentity identity, SlotContext slots, InsuranceEligibilityClient insurance, BookingService booking) {
        this.identity = identity; this.slots = slots; this.insurance = insurance; this.booking = booking;
    }

    @Operation(summary = "Request an appointment", description = "Supply an Idempotency-Key and either an eligibility check or an uninsured slot start.")
    @PostMapping("/api/v1/appointments")
    ResponseEntity<BookingService.Appointment> book(@RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "Idempotency-Key", required = false) String key, @RequestBody JsonNode body) {
        var patient = identity.requirePatient(authorization);
        if (key == null || key.isBlank() || key.length() > 128 || !key.chars().allMatch(c -> c >= 33 && c <= 126)) throw invalid();
        try {
            if (!body.isObject()) throw invalid();
            var proceedNode = body.get("proceedDespiteOutcome");
            if (proceedNode != null && !proceedNode.isBoolean()) throw invalid();
            boolean uninsured = body.path("withoutInsurance").isBoolean() && body.path("withoutInsurance").booleanValue();
            if (body.has("withoutInsurance") && !uninsured) throw invalid();
            if (uninsured && (body.has("eligibilityCheckId") || proceedNode != null || !body.path("slotStartAt").isTextual())) throw invalid();
            if (!uninsured && (!body.hasNonNull("eligibilityCheckId") || body.has("slotStartAt"))) throw invalid();
            java.time.Instant start = uninsured ? java.time.Instant.parse(body.get("slotStartAt").asText()) : null;
            var input = new BookingService.Input(uuid(body, "doctorId"), uuid(body, "slotId"), uninsured ? null : uuid(body, "eligibilityCheckId"), proceedNode == null ? null : proceedNode.booleanValue(), start);
            return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(booking.request(patient, key, input));
        } catch (IllegalArgumentException | java.time.DateTimeException ex) { throw invalid(); }
    }

    private UUID uuid(JsonNode body, String field) {
        if (!body.path(field).isTextual()) throw invalid();
        String value = body.path(field).asText(); UUID parsed = UUID.fromString(value);
        if (!parsed.toString().equalsIgnoreCase(value)) throw invalid();
        return parsed;
    }
    private AppointmentException invalid() { return new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid booking request."); }

    @Operation(summary = "Check insurance eligibility for an appointment")
    @PostMapping("/api/v1/appointments/eligibility-checks")
    ResponseEntity<InsuranceEligibilityClient.Result> check(@RequestHeader(value = "Authorization", required = false) String authorization, @RequestBody JsonNode body) {
        var patient = identity.requirePatient(authorization);
        var input = EligibilityInput.parse(body);
        slots.validate(input.doctorId(), input.slotId(), input.serviceDate());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(insurance.check(patient, input));
    }

    @ExceptionHandler(AppointmentException.class)
    ResponseEntity<Map<String, String>> error(AppointmentException ex) {
        return ResponseEntity.status(ex.status()).cacheControl(CacheControl.noStore()).body(Map.of("code", ex.code(), "message", ex.getMessage()));
    }
}
