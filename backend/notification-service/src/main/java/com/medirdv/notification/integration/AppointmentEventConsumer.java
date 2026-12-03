package com.medirdv.notification.integration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medirdv.notification.core.AppointmentEventProcessor;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(name="notification.events.enabled", havingValue="true")
public class AppointmentEventConsumer {
 private final ObjectMapper mapper; private final DoctorAccountClient doctors; private final AppointmentEventProcessor processor;
 AppointmentEventConsumer(ObjectMapper mapper, DoctorAccountClient doctors, AppointmentEventProcessor processor) { this.mapper = mapper; this.doctors = doctors; this.processor = processor; }
 @RabbitListener(queues="medirdv.notifications.appointments")
 public void receive(byte[] body) throws Exception {
  JsonNode e = mapper.readTree(body); JsonNode p = e.path("payload");
  String type = e.path("eventType").asText(); String status = p.path("status").asText();
  boolean valid = switch (type) {
   case "AppointmentRequested" -> status.equals("PENDING_CONFIRMATION");
   case "AppointmentConfirmed" -> status.equals("CONFIRMED");
   case "AppointmentDeclined" -> status.equals("DECLINED");
   case "AppointmentCompleted" -> status.equals("COMPLETED");
   case "AppointmentCancelled" -> (status.equals("CANCELLED_BY_PATIENT") && p.path("cancelledBy").asText().equals("PATIENT")) || (status.equals("CANCELLED_BY_DOCTOR") && p.path("cancelledBy").asText().equals("DOCTOR"));
   default -> false;
  };
  if (!valid || e.path("eventVersion").asInt() != 1) throw new IllegalArgumentException("Unsupported appointment event");
  UUID event = UUID.fromString(e.path("eventId").asText()); UUID appointment = UUID.fromString(p.path("appointmentId").asText()); UUID patient = UUID.fromString(p.path("patientId").asText()); UUID doctor = UUID.fromString(p.path("doctorId").asText()); UUID.fromString(p.path("slotId").asText());
  if (processor.alreadyProcessed(event)) return;
  UUID doctorAccount = doctors.account(doctor);
  try { processor.process(event, appointment, patient, doctorAccount, type); } catch (DuplicateKeyException duplicate) { if (!processor.alreadyProcessed(event)) throw duplicate; }
 }
}
