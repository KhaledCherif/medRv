package com.medirdv.insurance;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class DeclarationWriter {
    private final JdbcTemplate jdbc;
    private final MemberFingerprint fingerprint;
    DeclarationWriter(JdbcTemplate jdbc, MemberFingerprint fingerprint) { this.jdbc = jdbc; this.fingerprint = fingerprint; }
    @Transactional
    DeclarationService.Declaration write(DeclarationService.Input input, String fingerprint) {
        var matches = jdbc.query("SELECT doctor_id FROM eligibility_checks WHERE check_id = ? AND patient_id = ? AND service_code = ? AND service_date = ? AND member_fingerprint = ?",
                (rs, row) -> rs.getString(1), input.eligibilityId(), input.patient(), input.code(), input.date(), this.fingerprint.of(input.member()));
        if (matches.isEmpty()) throw new DeclarationService.InvalidContext();
        String status = "DEMO-ACTIVE".equals(input.member()) ? "ACCEPTED" : "REJECTED";
        Instant now = Instant.now(); UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO declarations (declaration_id, appointment_id, idempotency_key, payload_fingerprint, patient_id, doctor_id, eligibility_check_id, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, input.appointment(), input.key(), fingerprint, input.patient(), matches.get(0), input.eligibilityId(), status, OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
        return new DeclarationService.Declaration(id, input.appointment(), input.key(), fingerprint, input.patient(), matches.get(0), status, now);
    }
}
