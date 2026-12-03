package com.medirdv.scheduling.api;

import com.medirdv.scheduling.core.ScheduleService;
import com.medirdv.scheduling.core.ScheduleException;
import com.medirdv.scheduling.integration.DoctorIdentity;

import io.swagger.v3.oas.annotations.Operation;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/schedules")
class ScheduleController {
    private final DoctorIdentity identity;
    private final ScheduleService schedules;
    ScheduleController(DoctorIdentity identity, ScheduleService schedules) { this.identity = identity; this.schedules = schedules; }

    @Operation(summary = "Create a schedule for the signed-in doctor")
    @PostMapping
    ResponseEntity<ScheduleService.Schedule> create(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization, @RequestBody JsonNode body) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(schedules.create(identity.requireDoctor(authorization), body));
    }
    @Operation(summary = "List the signed-in doctor's schedules")
    @GetMapping("/me")
    ResponseEntity<List<ScheduleService.Schedule>> list(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(schedules.list(identity.requireDoctor(authorization)));
    }
    @Operation(summary = "Update a doctor's schedule")
    @PutMapping("/{scheduleId}")
    ResponseEntity<ScheduleService.Schedule> update(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization, @PathVariable String scheduleId, @RequestBody JsonNode body) {
        UUID doctorId = identity.requireDoctor(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(schedules.update(doctorId, parseId(scheduleId), body));
    }
    @Operation(summary = "Delete a doctor's schedule")
    @DeleteMapping("/{scheduleId}")
    ResponseEntity<Void> delete(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization, @PathVariable String scheduleId) {
        UUID doctorId = identity.requireDoctor(authorization);
        schedules.delete(doctorId, parseId(scheduleId));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    private UUID parseId(String value) {
        try { UUID id = UUID.fromString(value); if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException(); return id; }
        catch (IllegalArgumentException ex) { throw new ScheduleException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid schedule identifier."); }
    }
    @ExceptionHandler(ScheduleException.class)
    ResponseEntity<Map<String, String>> error(ScheduleException ex) { return ResponseEntity.status(ex.status()).cacheControl(CacheControl.noStore()).body(Map.of("code", ex.code(), "message", ex.getMessage())); }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> invalidBody() { return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("code", "VALIDATION_ERROR", "message", "Invalid schedule data.")); }
}
