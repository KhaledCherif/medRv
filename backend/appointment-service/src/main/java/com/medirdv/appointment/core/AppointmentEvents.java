package com.medirdv.appointment.core;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
final class AppointmentEvents {
 private AppointmentEvents() {}
 static void record(JdbcTemplate jdbc, UUID appointment, String type, String status, String cancelledBy, Instant time) {
  int inserted = jdbc.update("INSERT INTO appointment_event_outbox (event_id, appointment_id, patient_id, doctor_id, slot_id, occurred_at, event_type, appointment_status, cancelled_by) SELECT ?, appointment_id, patient_id, doctor_id, slot_id, ?, ?, ?, ? FROM appointments WHERE appointment_id = ?", UUID.randomUUID(), Timestamp.from(time), type, status, cancelledBy, appointment);
  if (inserted != 1) throw new IllegalStateException("Appointment event could not be recorded");
 }
}
