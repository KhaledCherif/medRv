package com.medirdv.notification.core;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class AppointmentEventProcessor {
 private final JdbcTemplate jdbc;
 public AppointmentEventProcessor(JdbcTemplate jdbc) { this.jdbc = jdbc; }
 public boolean alreadyProcessed(UUID event) { return Boolean.TRUE.equals(jdbc.queryForObject("SELECT COUNT(*) > 0 FROM processed_events WHERE event_id = ?", Boolean.class, event)); }
 @Transactional
 public void process(UUID event, UUID appointment, UUID patient, UUID doctor, String eventType) {
  String[] text = switch (eventType) {
   case "AppointmentRequested" -> new String[]{"APPOINTMENT_REQUESTED", "Demande de rendez-vous", "Une demande de rendez-vous a \u00e9t\u00e9 envoy\u00e9e."};
   case "AppointmentConfirmed" -> new String[]{"APPOINTMENT_CONFIRMED", "Rendez-vous confirm\u00e9", "Le rendez-vous a \u00e9t\u00e9 confirm\u00e9."};
   case "AppointmentDeclined" -> new String[]{"APPOINTMENT_DECLINED", "Demande refus\u00e9e", "La demande de rendez-vous a \u00e9t\u00e9 refus\u00e9e."};
   case "AppointmentCancelled" -> new String[]{"APPOINTMENT_CANCELLED", "Rendez-vous annul\u00e9", "Le rendez-vous a \u00e9t\u00e9 annul\u00e9."};
   case "AppointmentCompleted" -> new String[]{"APPOINTMENT_COMPLETED", "Rendez-vous termin\u00e9", "Le rendez-vous a \u00e9t\u00e9 marqu\u00e9 comme termin\u00e9."};
   default -> throw new IllegalArgumentException("Unsupported event");
  };
  jdbc.update("INSERT INTO processed_events(event_id, processed_at) VALUES (?, ?)", event, Timestamp.from(Instant.now()));
  create(patient, appointment, text);
  if (!doctor.equals(patient)) create(doctor, appointment, text);
 }
 private void create(UUID recipient, UUID appointment, String[] text) {
  UUID id = UUID.randomUUID(); Timestamp now = Timestamp.from(Instant.now());
  jdbc.update("INSERT INTO notifications(notification_id, recipient_id, type, title, message, related_appointment_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)", id, recipient, text[0], text[1], text[2], appointment, now);
  jdbc.update("INSERT INTO email_deliveries(notification_id, recipient_id, state, attempts, next_attempt_at) VALUES (?, ?, 'PENDING', 0, ?)", id, recipient, now);
 }
}
