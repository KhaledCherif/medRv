package com.medirdv.notification.config;
import org.springframework.amqp.core.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
@ConditionalOnProperty(name="notification.events.enabled", havingValue="true")
class AppointmentMessaging {
 @Bean TopicExchange appointmentExchange() { return new TopicExchange("mediRdv.appointments", true, false); }
 @Bean Queue appointmentNotificationQueue() { return QueueBuilder.durable("medirdv.notifications.appointments").deadLetterExchange("medirdv.notifications.dead").deadLetterRoutingKey("failed").build(); }
 @Bean Binding appointmentNotificationBinding(TopicExchange appointmentExchange, Queue appointmentNotificationQueue) { return BindingBuilder.bind(appointmentNotificationQueue).to(appointmentExchange).with("appointment.requested"); }
 @Bean DirectExchange notificationDeadExchange() { return new DirectExchange("medirdv.notifications.dead", true, false); }
 @Bean Queue notificationDeadQueue() { return QueueBuilder.durable("medirdv.notifications.dead").build(); }
 @Bean Binding notificationDeadBinding(DirectExchange notificationDeadExchange, Queue notificationDeadQueue) { return BindingBuilder.bind(notificationDeadQueue).to(notificationDeadExchange).with("failed"); }
}
