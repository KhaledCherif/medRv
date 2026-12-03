package com.medirdv.insurance.core;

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
    DeclarationWriter(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional
    DeclarationService.Declaration write(DeclarationService.Input input, String fingerprint, boolean simulateUnavailable) {
        var matches = jdbc.query("SELECT doctor_id, declaration_simulation FROM eligibility_checks WHERE check_id = ? AND patient_id = ? AND service_code = ? AND service_date = ?",
                (rs, row) -> new Context(rs.getString(1), rs.getString(2)), input.eligibilityId(), input.patient(), input.code(), input.date());
        if (matches.isEmpty()) throw new DeclarationService.InvalidContext();
        var context = matches.get(0);
        if (context.simulation() == null) throw new DeclarationService.InvalidContext();
        if ("UNAVAILABLE".equals(context.simulation()) && simulateUnavailable) throw new DeclarationService.Unavailable();
        String status = "ACCEPTED".equals(context.simulation()) ? "ACCEPTED" : "REJECTED";
        Instant now = Instant.now(); UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO declarations (declaration_id, appointment_id, idempotency_key, payload_fingerprint, patient_id, doctor_id, eligibility_check_id, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, input.appointment(), input.key(), fingerprint, input.patient(), context.doctor(), input.eligibilityId(), status, OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
        return new DeclarationService.Declaration(id, input.appointment(), input.key(), fingerprint, input.patient(), context.doctor(), status, now);
    }
    private record Context(String doctor, String simulation) {}
}
