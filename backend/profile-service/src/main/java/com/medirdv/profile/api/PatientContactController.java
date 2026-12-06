package com.medirdv.profile.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
class PatientContactController {
    private final JdbcTemplate jdbc;
    private final String secret;
    PatientContactController(JdbcTemplate jdbc, @Value("${profile.appointment-secret:}") String secret) { this.jdbc = jdbc; this.secret = secret; }

    @GetMapping("/api/v1/internal/patients/{patientId}/display-name")
    ResponseEntity<?> contact(@PathVariable UUID patientId, @RequestHeader(value = "Authorization", required = false) String authorization, HttpServletRequest request) {
        try {
            if ((!Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) && !request.isSecure() && !InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()) || secret.getBytes(StandardCharsets.UTF_8).length < 32 || authorization == null ||
                    !MessageDigest.isEqual(("Bearer " + secret).getBytes(StandardCharsets.UTF_8), authorization.getBytes(StandardCharsets.UTF_8)))
                return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        } catch (Exception ex) { return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED"); }
        var contacts = jdbc.query("SELECT first_name, last_name, phone FROM patient_profiles WHERE patient_id = ?",
                (rs, row) -> new Contact(rs.getString(1) + " " + rs.getString(2), rs.getString(3) == null || rs.getString(3).isBlank() ? null : rs.getString(3)), patientId);
        if (contacts.isEmpty()) return error(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND");
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(contacts.get(0));
    }
    private ResponseEntity<?> error(HttpStatus status, String code) { return ResponseEntity.status(status).header("Cache-Control", "no-store").body(Map.of("code", code, "message", "Patient contact unavailable.")); }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Contact(String displayName, String phone) {}
}
