package com.medirdv.appointment;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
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

    EligibilityController(PatientIdentity identity, SlotContext slots, InsuranceEligibilityClient insurance) {
        this.identity = identity; this.slots = slots; this.insurance = insurance;
    }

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
