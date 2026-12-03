package com.medirdv.appointment.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="appointment.events.enabled", havingValue="true")
public class AppointmentEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(AppointmentEventPublisher.class);
    private final JdbcTemplate jdbc; private final RabbitTemplate rabbit; private final ObjectMapper json;
    AppointmentEventPublisher(JdbcTemplate jdbc, RabbitTemplate rabbit, ObjectMapper json) { this.jdbc = jdbc; this.rabbit = rabbit; this.json = json; }
    record Event(UUID id, UUID appointment, UUID patient, UUID doctor, UUID slot, Instant time, String type, String status, String cancelledBy) {}
    @Scheduled(fixedDelayString="${appointment.events.retry-ms:10000}", initialDelayString="${appointment.events.retry-ms:10000}")
    public void publishPending() {
        var events = jdbc.query("SELECT event_id, appointment_id, patient_id, doctor_id, slot_id, occurred_at, event_type, appointment_status, cancelled_by FROM appointment_event_outbox WHERE published_at IS NULL ORDER BY occurred_at LIMIT 50",
            (rs,n) -> new Event(rs.getObject(1,UUID.class), rs.getObject(2,UUID.class), rs.getObject(3,UUID.class), rs.getObject(4,UUID.class), rs.getObject(5,UUID.class), rs.getTimestamp(6).toInstant(), rs.getString(7), rs.getString(8), rs.getString(9)));
        for (var event : events) {
            try {
                String eventName = switch (event.type()) {
                    case "REQUESTED" -> "AppointmentRequested";
                    case "CONFIRMED" -> "AppointmentConfirmed";
                    case "DECLINED" -> "AppointmentDeclined";
                    case "CANCELLED" -> "AppointmentCancelled";
                    case "COMPLETED" -> "AppointmentCompleted";
                    default -> throw new IllegalStateException("Unsupported appointment event type");
                };
                var payload = new HashMap<String, String>();
                payload.put("appointmentId", event.appointment().toString()); payload.put("patientId", event.patient().toString());
                payload.put("doctorId", event.doctor().toString()); payload.put("slotId", event.slot().toString()); payload.put("status", event.status());
                if (event.cancelledBy() != null) payload.put("cancelledBy", event.cancelledBy());
                var envelope = Map.of("eventId", event.id().toString(), "eventType", eventName, "eventVersion", 1, "occurredAt", event.time().toString(), "correlationId", event.appointment().toString(), "payload", payload);
                var props = new MessageProperties(); props.setContentType(MessageProperties.CONTENT_TYPE_JSON); props.setDeliveryMode(MessageDeliveryMode.PERSISTENT); props.setMessageId(event.id().toString());
                var correlation = new CorrelationData(event.id().toString());
                rabbit.send("mediRdv.appointments", "appointment." + event.type().toLowerCase(Locale.ROOT), new Message(json.writeValueAsBytes(envelope), props), correlation);
                var confirmation = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirmation.isAck() || correlation.getReturned() != null) throw new IllegalStateException("Event was not routed or acknowledged");
                jdbc.update("UPDATE appointment_event_outbox SET published_at = CURRENT_TIMESTAMP WHERE event_id = ? AND published_at IS NULL", event.id());
            } catch (Exception ex) { log.warn("Appointment event delivery deferred; retry will follow"); break; }
        }
    }
    @Configuration
    @ConditionalOnProperty(name="appointment.events.enabled", havingValue="true")
    static class Topology {
        @Bean TopicExchange appointmentExchange() { return new TopicExchange("mediRdv.appointments", true, false); }
        @Bean Queue appointmentNotificationQueue() { return QueueBuilder.durable("medirdv.notifications.appointments").deadLetterExchange("medirdv.notifications.dead").deadLetterRoutingKey("failed").build(); }
        @Bean DirectExchange notificationDeadExchange() { return new DirectExchange("medirdv.notifications.dead", true, false); }
        @Bean Queue notificationDeadQueue() { return QueueBuilder.durable("medirdv.notifications.dead").build(); }
        @Bean Binding notificationDeadBinding(DirectExchange notificationDeadExchange, Queue notificationDeadQueue) { return BindingBuilder.bind(notificationDeadQueue).to(notificationDeadExchange).with("failed"); }
        @Bean Binding appointmentNotificationBinding(TopicExchange appointmentExchange, Queue appointmentNotificationQueue) { return BindingBuilder.bind(appointmentNotificationQueue).to(appointmentExchange).with("appointment.*"); }
    }
}
