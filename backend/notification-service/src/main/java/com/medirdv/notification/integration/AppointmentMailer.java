package com.medirdv.notification.integration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
@Component
@ConditionalOnProperty(name="notification.email.enabled", havingValue="true")
public class AppointmentMailer {
 private final JavaMailSender sender; private final String from; private final String frontendUrl;
 AppointmentMailer(JavaMailSender sender, @Value("${spring.mail.username:}") String from, @Value("${notification.email.frontend-url}") String frontendUrl) { this.sender=sender; this.from=from; this.frontendUrl=frontendUrl; }
 public void send(String to, String title, String message) {
  if (from.isBlank()) throw new IllegalStateException("Mail sender not configured");
  var mail=new SimpleMailMessage(); mail.setFrom(from); mail.setTo(to); mail.setSubject("MediRDV - " + title); mail.setText(message + "\n\nConsultez votre compte MediRDV : " + frontendUrl); sender.send(mail);
 }
}
