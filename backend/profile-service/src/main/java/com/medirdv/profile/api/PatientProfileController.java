package com.medirdv.profile.api;

import com.medirdv.profile.core.PatientProfileService;
import com.medirdv.profile.core.ProfileException;
import com.medirdv.profile.integration.PatientIdentity;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patients/me")
class PatientProfileController {
    private final PatientIdentity identity;
    private final PatientProfileService profiles;
    PatientProfileController(PatientIdentity identity, PatientProfileService profiles) { this.identity = identity; this.profiles = profiles; }

    @Operation(summary = "Get the signed-in patient's profile")
    @GetMapping
    PatientProfileService.PatientProfile get(@RequestHeader(value = "Authorization", required = false) String auth, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return profiles.get(identity.requirePatient(auth));
    }

    @Operation(summary = "Create or update the signed-in patient's profile")
    @PutMapping
    PatientProfileService.PatientProfile put(@RequestHeader(value = "Authorization", required = false) String auth, @RequestBody JsonNode body, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return profiles.save(identity.requirePatient(auth), body, true);
    }

    @Operation(summary = "Update selected patient profile fields")
    @PatchMapping
    PatientProfileService.PatientProfile patch(@RequestHeader(value = "Authorization", required = false) String auth, @RequestBody JsonNode body, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return profiles.save(identity.requirePatient(auth), body, false);
    }

    @ExceptionHandler(ProfileException.class)
    ResponseEntity<Map<String, String>> error(ProfileException ex) { return ResponseEntity.status(ex.status()).header("Cache-Control", "no-store").body(Map.of("code", ex.code(), "message", ex.getMessage())); }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> invalidBody() { return ResponseEntity.badRequest().body(Map.of("code", "VALIDATION_ERROR", "message", "Invalid profile data.")); }
}
