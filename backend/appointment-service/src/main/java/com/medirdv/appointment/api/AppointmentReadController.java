package com.medirdv.appointment.api;

import com.medirdv.appointment.integration.PatientContactClient;
import com.medirdv.appointment.integration.DeclarationClient;

import com.medirdv.appointment.core.AppointmentActor;
import com.medirdv.appointment.core.AppointmentQueries;
import com.medirdv.appointment.core.AppointmentException;
import com.medirdv.appointment.core.DeclarationWorkflow;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class AppointmentReadController {
    private final AppointmentActor actors;
    private final AppointmentQueries appointments;
    private final DeclarationWorkflow declarations;
    private final PatientContactClient contacts;
    AppointmentReadController(AppointmentActor actors, AppointmentQueries appointments, DeclarationWorkflow declarations, PatientContactClient contacts) { this.actors = actors; this.appointments = appointments; this.declarations = declarations; this.contacts = contacts; }

    @GetMapping("/api/v1/appointments/me")
    ResponseEntity<AppointmentQueries.Page> list(@RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") String page, @RequestParam(defaultValue = "20") String size) {
        var actor = actors.require(authorization);
        try { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(appointments.list(actor, status, Integer.parseInt(page), Integer.parseInt(size))); }
        catch (NumberFormatException ex) { throw invalid(); }
    }

    @GetMapping("/api/v1/appointments/{appointmentId}")
    ResponseEntity<AppointmentQueries.Appointment> get(@RequestHeader(value = "Authorization", required = false) String authorization, @PathVariable String appointmentId) {
        var actor = actors.require(authorization);
        UUID id;
        try { id = UUID.fromString(appointmentId); if (!id.toString().equalsIgnoreCase(appointmentId)) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException ex) { throw invalid(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(appointments.get(actor, id));
    }
    @GetMapping("/api/v1/appointments/{appointmentId}/declaration")
    ResponseEntity<DeclarationClient.Status> declaration(@RequestHeader(value = "Authorization", required = false) String authorization, @PathVariable String appointmentId) {
        var actor = actors.require(authorization);
        UUID id;
        try { id = UUID.fromString(appointmentId); if (!id.toString().equalsIgnoreCase(appointmentId)) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException ex) { throw invalid(); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(declarations.status(actor, id));
    }
    @GetMapping("/api/v1/appointments/{appointmentId}/patient-name")
    ResponseEntity<PatientContactClient.Contact> contact(@RequestHeader(value = "Authorization", required = false) String authorization, @PathVariable String appointmentId) {
        var actor = actors.require(authorization);
        UUID id;
        try { id = UUID.fromString(appointmentId); if (!id.toString().equalsIgnoreCase(appointmentId)) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException ex) { throw invalid(); }
        var appointment = appointments.get(actor, id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(contacts.get(id, appointment.patientId()));
    }
    @ExceptionHandler(AppointmentException.class)
    ResponseEntity<Map<String, String>> error(AppointmentException ex) {
        return ResponseEntity.status(ex.status()).cacheControl(CacheControl.noStore()).body(Map.of("code", ex.code(), "message", ex.getMessage()));
    }
    private AppointmentException invalid() { return new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid appointment request."); }
}
