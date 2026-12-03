package com.medirdv.profile.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorProfileService {
    private static final Set<String> FIELDS = Set.of("displayName", "bio", "phone", "timezone", "specialtyIds");
    private final JdbcTemplate jdbc;
    DoctorProfileService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Specialty> specialties() {
        return jdbc.query("SELECT specialty_id, name FROM specialties ORDER BY name", (rs, row) -> new Specialty(rs.getObject(1, UUID.class), rs.getString(2)));
    }

    public DoctorProfile get(UUID userId) {
        var rows = jdbc.query("SELECT doctor_id, display_name, bio, phone, timezone FROM doctor_profiles WHERE user_id = ?",
                (rs, row) -> new Details(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), userId);
        if (rows.isEmpty()) throw new ProfileException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Doctor profile not found.");
        Details d = rows.get(0);
        var specialties = jdbc.query("SELECT s.specialty_id, s.name FROM specialties s JOIN doctor_specialties ds ON ds.specialty_id = s.specialty_id WHERE ds.doctor_id = ? ORDER BY s.name",
                (rs, row) -> new Specialty(rs.getObject(1, UUID.class), rs.getString(2)), d.id());
        return new DoctorProfile(d.id(), d.name(), d.bio(), d.phone(), d.timezone(), specialties);
    }

    @Transactional
    public DoctorProfile save(UUID userId, JsonNode body) {
        List<UUID> selected = validate(body);
        if (selected != null) for (UUID id : selected) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM specialties WHERE specialty_id = ?", Integer.class, id);
            if (count == null || count != 1) throw invalid();
        }
        var rows = jdbc.query("SELECT doctor_id, bio, phone, timezone FROM doctor_profiles WHERE user_id = ? FOR UPDATE",
                (rs, row) -> new Details(rs.getObject(1, UUID.class), null, rs.getString(2), rs.getString(3), rs.getString(4)), userId);
        Details old = rows.isEmpty() ? new Details(UUID.randomUUID(), null, null, null, null) : rows.get(0);
        String bio = value(body, "bio", old.bio());
        String phone = value(body, "phone", old.phone());
        String timezone = value(body, "timezone", old.timezone());
        if (rows.isEmpty()) jdbc.update("INSERT INTO doctor_profiles (doctor_id, user_id, display_name, bio, phone, timezone) VALUES (?, ?, ?, ?, ?, ?)", old.id(), userId, body.get("displayName").textValue(), bio, phone, timezone);
        else jdbc.update("UPDATE doctor_profiles SET display_name = ?, bio = ?, phone = ?, timezone = ? WHERE user_id = ?", body.get("displayName").textValue(), bio, phone, timezone, userId);
        if (selected != null) {
            jdbc.update("DELETE FROM doctor_specialties WHERE doctor_id = ?", old.id());
            for (UUID id : selected) jdbc.update("INSERT INTO doctor_specialties (doctor_id, specialty_id) VALUES (?, ?)", old.id(), id);
        }
        return get(userId);
    }

    private List<UUID> validate(JsonNode body) {
        if (body == null || !body.isObject() || !body.has("displayName") || !body.get("displayName").isTextual() || body.get("displayName").textValue().isBlank() || body.get("displayName").textValue().length() > 120) throw invalid();
        var names = body.fieldNames();
        while (names.hasNext()) if (!FIELDS.contains(names.next())) throw invalid();
        for (String field : List.of("bio", "phone", "timezone")) if (body.has(field)) {
            if (!body.get(field).isTextual()) throw invalid();
            String value = body.get(field).textValue();
            int max = field.equals("bio") ? 3000 : field.equals("phone") ? 40 : 100;
            if (value.length() > max) throw invalid();
            if (field.equals("timezone")) try { ZoneId.of(value); } catch (DateTimeException ex) { throw invalid(); }
        }
        if (!body.has("specialtyIds")) return null;
        if (!body.get("specialtyIds").isArray()) throw invalid();
        List<UUID> ids = new ArrayList<>();
        Set<UUID> unique = new HashSet<>();
        for (JsonNode node : body.get("specialtyIds")) {
            if (!node.isTextual()) throw invalid();
            try { UUID id = UUID.fromString(node.textValue()); if (!unique.add(id)) throw invalid(); ids.add(id); }
            catch (IllegalArgumentException ex) { throw invalid(); }
        }
        return ids;
    }
    private String value(JsonNode body, String key, String old) { return body.has(key) ? body.get(key).textValue() : old; }
    private ProfileException invalid() { return new ProfileException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid doctor profile data."); }
    record Details(UUID id, String name, String bio, String phone, String timezone) {}
    public record Specialty(UUID specialtyId, String name) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DoctorProfile(UUID doctorId, String displayName, String bio, String phone, String timezone, List<Specialty> specialties) {}
}
