package com.medirdv.profile.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DoctorDiscoveryService {
    private final JdbcTemplate jdbc;
    DoctorDiscoveryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public SearchResult search(String text, UUID specialtyId, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> parameters = new ArrayList<>();
        if (text != null && !text.isBlank()) {
            where.append(" AND LOWER(d.display_name) LIKE ? ESCAPE '!'");
            parameters.add("%" + text.trim().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (specialtyId != null) {
            where.append(" AND EXISTS (SELECT 1 FROM doctor_specialties ds WHERE ds.doctor_id = d.doctor_id AND ds.specialty_id = ?)");
            parameters.add(specialtyId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM doctor_profiles d" + where, Long.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size);
        pageParameters.add((long) page * size);
        List<Details> doctors = jdbc.query("SELECT d.doctor_id, d.display_name, d.bio, d.phone, d.timezone FROM doctor_profiles d" + where + " ORDER BY LOWER(d.display_name), d.doctor_id LIMIT ? OFFSET ?",
                (rs, row) -> new Details(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), pageParameters.toArray());
        List<Summary> items = doctors.stream().map(d -> new Summary(d.id(), d.name(), d.bio(), d.timezone(), specialties(d.id()))).toList();
        return new SearchResult(items, page, size, total == null ? 0 : total);
    }

    public Profile get(UUID id) {
        var rows = jdbc.query("SELECT doctor_id, display_name, bio, phone, timezone FROM doctor_profiles WHERE doctor_id = ?",
                (rs, row) -> new Details(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), id);
        if (rows.isEmpty()) throw new ProfileException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Doctor profile not found.");
        Details d = rows.get(0);
        return new Profile(d.id(), d.name(), d.bio(), d.phone(), d.timezone(), specialties(d.id()));
    }

    private List<DoctorProfileService.Specialty> specialties(UUID id) {
        return jdbc.query("SELECT s.specialty_id, s.name FROM specialties s JOIN doctor_specialties ds ON ds.specialty_id = s.specialty_id WHERE ds.doctor_id = ? ORDER BY s.name",
                (rs, row) -> new DoctorProfileService.Specialty(rs.getObject(1, UUID.class), rs.getString(2)), id);
    }
    record Details(UUID id, String name, String bio, String phone, String timezone) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Summary(UUID doctorId, String displayName, String bio, String timezone, List<DoctorProfileService.Specialty> specialties) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Profile(UUID doctorId, String displayName, String bio, String phone, String timezone, List<DoctorProfileService.Specialty> specialties) {}
    public record SearchResult(List<Summary> items, int page, int size, long totalItems) {}
}
