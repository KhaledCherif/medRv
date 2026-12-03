package com.medirdv.notification.integration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AppointmentMailerTest {
 @Test void sendsMinimalAppointmentUpdate() {
  var sender=mock(JavaMailSender.class);
  var mailer=new AppointmentMailer(sender,"sender@example.test","http://localhost:14200");
  mailer.send("recipient@example.test","Rendez-vous confirme","Votre rendez-vous est confirme.");
  var captured=ArgumentCaptor.forClass(SimpleMailMessage.class); verify(sender).send(captured.capture());
  var message=captured.getValue(); assertArrayEquals(new String[]{"recipient@example.test"},message.getTo());
  assertTrue(message.getSubject().contains("MediRDV")); assertTrue(message.getText().contains("http://localhost:14200"));
 }
}
