package com.medirdv.profile.api;

import com.medirdv.profile.core.ProfileException;
import com.medirdv.profile.core.DoctorDiscoveryService;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class DoctorDiscoveryController {
    private final DoctorDiscoveryService doctors;
    DoctorDiscoveryController(DoctorDiscoveryService doctors) { this.doctors = doctors; }

    @GetMapping("/api/v1/doctors")
    DoctorDiscoveryService.SearchResult search(@RequestParam(required = false) String q,
            @RequestParam(required = false) String specialtyId, @RequestParam(defaultValue = "0") String page,
            @RequestParam(defaultValue = "20") String size) {
        if (q != null && q.length() > 100) throw invalid();
        int pageNumber = number(page, 0, Integer.MAX_VALUE);
        int pageSize = number(size, 1, 100);
        return doctors.search(q, specialtyId == null ? null : uuid(specialtyId), pageNumber, pageSize);
    }

    @GetMapping("/api/v1/doctors/{doctorId}")
    DoctorDiscoveryService.Profile get(@PathVariable String doctorId) { return doctors.get(uuid(doctorId)); }

    private int number(String value, int min, int max) {
        try { int n = Integer.parseInt(value); if (n < min || n > max) throw invalid(); return n; }
        catch (NumberFormatException ex) { throw invalid(); }
    }
    private UUID uuid(String value) {
        try { UUID id = UUID.fromString(value); if (!id.toString().equalsIgnoreCase(value)) throw invalid(); return id; }
        catch (IllegalArgumentException ex) { throw invalid(); }
    }
    private ProfileException invalid() { return new ProfileException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid search or doctor identifier."); }
    @ExceptionHandler(ProfileException.class)
    ResponseEntity<Map<String, String>> error(ProfileException ex) { return ResponseEntity.status(ex.status()).body(Map.of("code", ex.code(), "message", ex.getMessage())); }
}
