package com.medirdv.appointment.api;

import com.medirdv.appointment.core.AppointmentActor;
import com.medirdv.appointment.core.AppointmentQueries;
import com.medirdv.appointment.core.AppointmentException;
import com.medirdv.appointment.core.DoctorDecisionService;
import com.medirdv.appointment.core.CancellationService;
import com.medirdv.appointment.core.CompletionService;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class DoctorDecisionController {
    private final AppointmentActor actors;
    private final DoctorDecisionService decisions;
    private final CancellationService cancellations;
    private final CompletionService completions;
    DoctorDecisionController(AppointmentActor actors, DoctorDecisionService decisions, CancellationService cancellations, CompletionService completions) { this.actors = actors; this.decisions = decisions; this.cancellations = cancellations; this.completions = completions; }

    @PostMapping("/api/v1/appointments/{appointmentId}/confirm")
    ResponseEntity<AppointmentQueries.Appointment> confirm(@RequestHeader(value = "Authorization", required = false) String auth, @RequestHeader(value = "Idempotency-Key", required = false) String key, @PathVariable String appointmentId) {
        return perform(auth, key, appointmentId, "CONFIRM", null);
    }
    @PostMapping("/api/v1/appointments/{appointmentId}/decline")
    ResponseEntity<AppointmentQueries.Appointment> decline(@RequestHeader(value = "Authorization", required = false) String auth, @RequestHeader(value = "Idempotency-Key", required = false) String key, @PathVariable String appointmentId, @RequestBody(required = false) JsonNode body) {
        if (body != null && (!body.isObject() || (body.has("reason") && (!body.get("reason").isTextual() || body.get("reason").asText().length() > 500)))) throw invalid();
        String reason = body != null && body.has("reason") ? body.get("reason").asText() : null;
        return perform(auth, key, appointmentId, "DECLINE", reason);
    }
    @PostMapping("/api/v1/appointments/{appointmentId}/cancel")
    ResponseEntity<AppointmentQueries.Appointment> cancel(@RequestHeader(value = "Authorization", required = false) String auth, @RequestHeader(value = "Idempotency-Key", required = false) String key, @PathVariable String appointmentId, @RequestBody(required = false) JsonNode body) {
        if (body != null && (!body.isObject() || (body.has("reason") && (!body.get("reason").isTextual() || body.get("reason").asText().length() > 500)))) throw invalid();
        String reason = body != null && body.has("reason") ? body.get("reason").asText() : null;
        var actor = actors.require(auth);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cancellations.cancel(actor, parseId(appointmentId), validateKey(key), reason));
    }
    @PostMapping("/api/v1/appointments/{appointmentId}/complete")
    ResponseEntity<AppointmentQueries.Appointment> complete(@RequestHeader(value = "Authorization", required = false) String auth, @RequestHeader(value = "Idempotency-Key", required = false) String key, @PathVariable String appointmentId) {
        var actor = actors.require(auth);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(completions.complete(actor, parseId(appointmentId), validateKey(key)));
    }
    private ResponseEntity<AppointmentQueries.Appointment> perform(String auth, String key, String value, String action, String reason) {
        var actor = actors.require(auth);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(decisions.decide(actor, parseId(value), validateKey(key), action, reason));
    }
    private String validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128 || !key.chars().allMatch(c -> c >= 33 && c <= 126)) throw invalid();
        return key;
    }
    private UUID parseId(String value) {
        UUID id;
        try { id = UUID.fromString(value); if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException ex) { throw invalid(); }
        return id;
    }
    @ExceptionHandler(AppointmentException.class)
    ResponseEntity<Map<String, String>> error(AppointmentException ex) {
        return ResponseEntity.status(ex.status()).cacheControl(CacheControl.noStore()).body(Map.of("code", ex.code(), "message", ex.getMessage()));
    }
    private AppointmentException invalid() { return new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid decision request."); }
}
