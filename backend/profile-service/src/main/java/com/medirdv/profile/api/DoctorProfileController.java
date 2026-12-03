package com.medirdv.profile.api;

import com.medirdv.profile.core.ProfileException;
import com.medirdv.profile.core.DoctorProfileService;
import com.medirdv.profile.integration.PatientIdentity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

@RestController
class DoctorProfileController {
    private final PatientIdentity identity;
    private final DoctorProfileService profiles;
    DoctorProfileController(PatientIdentity identity, DoctorProfileService profiles) { this.identity = identity; this.profiles = profiles; }
    @GetMapping("/api/v1/specialties")
    List<DoctorProfileService.Specialty> specialties() { return profiles.specialties(); }
    @GetMapping("/api/v1/doctors/me")
    DoctorProfileService.DoctorProfile get(@RequestHeader(value = "Authorization", required = false) String auth, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return profiles.get(identity.requireDoctor(auth));
    }
    @PutMapping("/api/v1/doctors/me")
    DoctorProfileService.DoctorProfile put(@RequestHeader(value = "Authorization", required = false) String auth, @RequestBody JsonNode body, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return profiles.save(identity.requireDoctor(auth), body);
    }
    @ExceptionHandler(ProfileException.class)
    ResponseEntity<Map<String, String>> error(ProfileException ex) { return ResponseEntity.status(ex.status()).header("Cache-Control", "no-store").body(Map.of("code", ex.code(), "message", ex.getMessage())); }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> invalidBody() { return ResponseEntity.badRequest().body(Map.of("code", "VALIDATION_ERROR", "message", "Invalid doctor profile data.")); }
}
