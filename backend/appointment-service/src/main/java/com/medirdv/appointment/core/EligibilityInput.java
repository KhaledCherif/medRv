package com.medirdv.appointment.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;

public record EligibilityInput(UUID doctorId, UUID slotId, Member member, String serviceCode, LocalDate serviceDate) {
    public record Member(String memberNumber, String givenName, String familyName, String insurerCode, String dateOfBirth) {}

    public static EligibilityInput parse(JsonNode body) {
        try {
            JsonNode member = body.path("member");
            String birth = optional(member, "dateOfBirth");
            if (birth != null) LocalDate.parse(birth);
            return new EligibilityInput(uuid(required(body, "doctorId")), uuid(required(body, "slotId")),
                    new Member(required(member, "memberNumber"), required(member, "givenName"), required(member, "familyName"), optional(member, "insurerCode"), birth),
                    required(body, "serviceCode"), LocalDate.parse(required(body, "serviceDate")));
        } catch (RuntimeException ex) { throw new AppointmentException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid eligibility request."); }
    }
    private static UUID uuid(String text) { UUID value = UUID.fromString(text); if (!value.toString().equalsIgnoreCase(text)) throw new IllegalArgumentException(); return value; }
    private static String required(JsonNode node, String name) {
        if (!node.isObject() || !node.path(name).isTextual()) throw new IllegalArgumentException();
        String value = node.path(name).asText();
        if (value.isBlank() || value.length() > 100) throw new IllegalArgumentException();
        return value;
    }
    private static String optional(JsonNode node, String name) {
        if (!node.has(name)) return null;
        return required(node, name);
    }
}
