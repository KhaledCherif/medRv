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
 public void process(UUID event, UUID appointment, UUID patient, UUID doctor) {
  jdbc.update("INSERT INTO processed_events(event_id, processed_at) VALUES (?, ?)", event, Timestamp.from(Instant.now()));
  create(patient, appointment, "Demande de rendez-vous envoy?e", "Votre demande de rendez-vous a ?t? envoy?e.");
  if (!doctor.equals(patient)) create(doctor, appointment, "Nouvelle demande de rendez-vous", "Une demande de rendez-vous est en attente.");
 }
 private void create(UUID recipient, UUID appointment, String title, String message) {
  jdbc.update("INSERT INTO notifications(notification_id, recipient_id, type, title, message, related_appointment_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), recipient, "APPOINTMENT_REQUESTED", title, message, appointment, Timestamp.from(Instant.now()));
 }
}
