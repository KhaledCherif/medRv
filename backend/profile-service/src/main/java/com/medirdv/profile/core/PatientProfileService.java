package com.medirdv.profile.core;

import com.medirdv.profile.integration.MembershipClient;
import com.medirdv.profile.security.InsuranceNumberEncryption;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.sql.SQLException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientProfileService {
    private static final Set<String> FIELDS = Set.of("firstName", "lastName", "phone", "dateOfBirth", "address", "insuranceNumber");
    private final JdbcTemplate jdbc;
    private final MembershipClient membership;
    private final InsuranceNumberEncryption encryption;
    PatientProfileService(JdbcTemplate jdbc, MembershipClient membership, InsuranceNumberEncryption encryption) { this.jdbc = jdbc; this.membership = membership; this.encryption = encryption; }

    public PatientProfile get(UUID id) {
        return jdbc.query("SELECT first_name, last_name, phone, insurance_number_encrypted FROM patient_profiles WHERE patient_id = ?",
                (rs, row) -> new PatientProfile(id, rs.getString(1), rs.getString(2), rs.getString(3), encryption.decrypt(rs.getString(4))), id)
                .stream().findFirst().orElseThrow(() -> new ProfileException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Patient profile not found."));
    }

    @Transactional
    public PatientProfile save(UUID id, JsonNode body, boolean replace) {
        validate(body, replace);
        String encryptedInsurance = null;
        String fingerprint = null;
        if (body.has("insuranceNumber")) {
            membership.verify(id, body.get("insuranceNumber").textValue());
            encryptedInsurance = encryption.encrypt(body.get("insuranceNumber").textValue());
            fingerprint = encryption.fingerprint(body.get("insuranceNumber").textValue());
        }
        var rows = jdbc.query("SELECT first_name, last_name, phone, date_of_birth, address FROM patient_profiles WHERE patient_id = ? FOR UPDATE",
                (rs, row) -> new Stored(rs.getString(1), rs.getString(2), rs.getString(3), rs.getObject(4, LocalDate.class), rs.getString(5)), id);
        if (rows.isEmpty() && !replace) throw new ProfileException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Patient profile not found.");
        Stored old = rows.isEmpty() ? new Stored(null, null, null, null, null) : rows.get(0);
        String first = value(body, "firstName", old.first());
        String last = value(body, "lastName", old.last());
        String phone = value(body, "phone", old.phone());
        LocalDate birth = body.has("dateOfBirth") ? LocalDate.parse(body.get("dateOfBirth").textValue()) : old.birth();
        String address = value(body, "address", old.address());
        try {
            if (rows.isEmpty()) jdbc.update("INSERT INTO patient_profiles (patient_id, first_name, last_name, phone, date_of_birth, address, insurance_number_encrypted, insurance_number_fingerprint) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, first, last, phone, birth, address, encryptedInsurance, fingerprint);
            else if (encryptedInsurance != null) jdbc.update("UPDATE patient_profiles SET first_name = ?, last_name = ?, phone = ?, date_of_birth = ?, address = ?, insurance_number_encrypted = ?, insurance_number_fingerprint = ? WHERE patient_id = ?", first, last, phone, birth, address, encryptedInsurance, fingerprint, id);
            else jdbc.update("UPDATE patient_profiles SET first_name = ?, last_name = ?, phone = ?, date_of_birth = ?, address = ? WHERE patient_id = ?", first, last, phone, birth, address, id);
        } catch (DataIntegrityViolationException ex) {
            if (isInsuranceConflict(ex)) throw new ProfileException(HttpStatus.CONFLICT, "INSURANCE_NUMBER_IN_USE", "Insurance number is already assigned to another account.");
            throw ex;
        }
        return get(id);
    }

    private void validate(JsonNode body, boolean replace) {
        if (body == null || !body.isObject() || body.isEmpty()) throw invalid();
        if (replace && (!body.has("firstName") || !body.has("lastName"))) throw invalid();
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            JsonNode node = body.get(name);
            if (!FIELDS.contains(name) || !node.isTextual()) throw invalid();
            String value = node.textValue();
            int max = switch (name) { case "phone" -> 40; case "address" -> 500; case "dateOfBirth" -> 10; default -> 100; };
            if (value.length() > max || ((name.equals("firstName") || name.equals("lastName") || name.equals("insuranceNumber")) && value.isBlank())) throw invalid();
            if (name.equals("dateOfBirth")) try { LocalDate.parse(value); } catch (DateTimeParseException ex) { throw invalid(); }
        }
    }
    private String value(JsonNode body, String key, String old) { return body.has(key) ? body.get(key).textValue() : old; }
    private ProfileException invalid() { return new ProfileException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid profile data."); }
    private boolean isInsuranceConflict(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState()) && sql.getMessage() != null
                    && sql.getMessage().toLowerCase(Locale.ROOT).contains("uq_patient_insurance_fingerprint")) return true;
        }
        return false;
    }
    record Stored(String first, String last, String phone, LocalDate birth, String address) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PatientProfile(UUID patientId, String firstName, String lastName, String phone, String insuranceNumber) {}
}
