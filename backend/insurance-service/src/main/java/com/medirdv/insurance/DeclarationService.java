package com.medirdv.insurance;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class DeclarationService {
    private final JdbcTemplate jdbc;
    private final DeclarationWriter writer;
    private final String secret;
    private final boolean simulateUnavailable;
    DeclarationService(JdbcTemplate jdbc, DeclarationWriter writer, @Value("${insurance.appointment-secret:}") String secret,
                       @Value("${insurance.declaration-unavailable-enabled:true}") boolean simulateUnavailable) {
        this.jdbc = jdbc; this.writer = writer; this.secret = secret; this.simulateUnavailable = simulateUnavailable;
    }
    record Input(String key, String appointment, String patient, UUID eligibilityId, String member, String insurer, String given, String family, String birth, String code, LocalDate date) {}
    record Declaration(UUID id, String appointment, String key, String fingerprint, String patient, String doctor, String status, Instant created) {}
    static class Conflict extends RuntimeException {}
    static class InvalidContext extends RuntimeException {}
    static class Unavailable extends RuntimeException {}

    Declaration submit(Input input) {
        String fingerprint = fingerprint(input);
        Declaration existing = byKey(input.key());
        if (existing != null) return same(existing, fingerprint);
        if (simulateUnavailable && "DEMO-UNAVAILABLE".equals(input.member())) throw new Unavailable();
        try { return writer.write(input, fingerprint); }
        catch (DataIntegrityViolationException ex) {
            existing = byKey(input.key());
            if (existing != null) return same(existing, fingerprint);
            if (byAppointment(input.appointment()) != null) throw new Conflict();
            throw ex;
        }
    }
    Declaration read(UUID id, String role, String actor) {
        return jdbc.query("SELECT declaration_id, appointment_id, idempotency_key, payload_fingerprint, patient_id, doctor_id, status, created_at FROM declarations WHERE declaration_id = ? AND ((? = 'PATIENT' AND patient_id = ?) OR (? = 'DOCTOR' AND doctor_id = ?))",
                (rs, row) -> new Declaration(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getObject(8, OffsetDateTime.class).toInstant()), id, role, actor, role, actor).stream().findFirst().orElse(null);
    }
    private Declaration byKey(String key) { return query("idempotency_key", key); }
    private Declaration byAppointment(String id) { return query("appointment_id", id); }
    private Declaration query(String column, String value) {
        return jdbc.query("SELECT declaration_id, appointment_id, idempotency_key, payload_fingerprint, patient_id, doctor_id, status, created_at FROM declarations WHERE " + column + " = ?",
                (rs, row) -> new Declaration(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getObject(8, OffsetDateTime.class).toInstant()), value).stream().findFirst().orElse(null);
    }
    private Declaration same(Declaration existing, String fingerprint) {
        if (!MessageDigest.isEqual(existing.fingerprint().getBytes(StandardCharsets.US_ASCII), fingerprint.getBytes(StandardCharsets.US_ASCII))) throw new Conflict();
        return existing;
    }
    private String fingerprint(Input input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update("medirdv/insurance/declaration/v1".getBytes(StandardCharsets.UTF_8));
            for (String value : new String[] {input.appointment(), input.patient(), input.eligibilityId().toString(), input.member(), input.insurer(), input.given(), input.family(), input.birth(), input.code(), input.date().toString()}) {
                byte[] b = value.getBytes(StandardCharsets.UTF_8);
                mac.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array()); mac.update(b);
            }
            return Base64.getEncoder().encodeToString(mac.doFinal());
        } catch (Exception ex) { throw new IllegalStateException("Unable to calculate declaration fingerprint", ex); }
    }
}
