package com.medirdv.insurance.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EligibilityService {
    private final JdbcTemplate jdbc;
    private final MemberFingerprint fingerprint;
    private final String[] covered, notCovered, unavailable;
    EligibilityService(JdbcTemplate jdbc, MemberFingerprint fingerprint, @Value("${insurance.covered-members:DEMO-ACTIVE}") String covered,
            @Value("${insurance.not-covered-members:DEMO-SECOND}") String notCovered,
            @Value("${insurance.unavailable-members:DEMO-UNAVAILABLE}") String unavailable) {
        this.jdbc = jdbc; this.fingerprint = fingerprint; this.covered = covered.split(","); this.notCovered = notCovered.split(","); this.unavailable = unavailable.split(",");
    }

    @Transactional
    public Check create(String patient, String doctor, String slot, String member, String serviceCode, LocalDate serviceDate) {
        String outcome = contains(unavailable, member) ? "SERVICE_UNAVAILABLE" : contains(covered, member) ? "COVERED" : "NOT_COVERED";
        if (contains(notCovered, member)) outcome = "NOT_COVERED";
        Instant now = Instant.now();
        Check check = new Check(UUID.randomUUID(), patient, doctor, slot, outcome, now, now.plusSeconds(900), serviceCode, serviceDate);
        String declaration = "SERVICE_UNAVAILABLE".equals(outcome) ? "UNAVAILABLE" : "COVERED".equals(outcome) ? "ACCEPTED" : "REJECTED";
        jdbc.update("INSERT INTO eligibility_checks (check_id, patient_id, doctor_id, slot_id, service_code, service_date, outcome, checked_at, expires_at, member_fingerprint, declaration_simulation) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                check.id(), patient, doctor, slot, serviceCode, serviceDate, outcome, OffsetDateTime.ofInstant(now, ZoneOffset.UTC), OffsetDateTime.ofInstant(check.expires(), ZoneOffset.UTC), fingerprint.of(member), declaration);
        return check;
    }

    public Check find(UUID id, String patient) {
        return jdbc.query("SELECT check_id, patient_id, doctor_id, slot_id, outcome, checked_at, expires_at, service_code, service_date FROM eligibility_checks WHERE check_id = ? AND patient_id = ?",
                (rs, row) -> new Check(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getObject(6, OffsetDateTime.class).toInstant(), rs.getObject(7, OffsetDateTime.class).toInstant(), rs.getString(8), rs.getObject(9, LocalDate.class)), id, patient)
                .stream().findFirst().orElse(null);
    }
    private boolean contains(String[] list, String member) { return Arrays.stream(list).map(String::trim).anyMatch(member::equals); }
    public record Check(UUID id, String patient, String doctor, String slot, String outcome, Instant checked, Instant expires, String serviceCode, LocalDate serviceDate) {}
}
