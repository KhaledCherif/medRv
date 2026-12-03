package com.medirdv.notification.core;
import com.medirdv.notification.integration.AppointmentMailer;
import com.medirdv.notification.integration.VerifiedEmailClient;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@SpringBootTest
class EmailDeliveryWorkerTest {
 @Autowired JdbcTemplate jdbc; @Autowired TransactionTemplate tx; @Autowired AppointmentEventProcessor processor;
 @MockBean VerifiedEmailClient addresses; @MockBean AppointmentMailer mailer;
 @Test void sendsOnceAndKeepsFailedEmailIndependentFromInAppNotification() {
  jdbc.update("DELETE FROM email_deliveries"); jdbc.update("DELETE FROM notifications"); jdbc.update("DELETE FROM processed_events");
  UUID patient=UUID.randomUUID(), doctor=UUID.randomUUID(), app=UUID.randomUUID();
  processor.process(UUID.randomUUID(),app,patient,doctor,"AppointmentConfirmed");
  when(addresses.email(patient)).thenReturn("patient@example.test");
  when(addresses.email(doctor)).thenThrow(new IllegalStateException("synthetic unavailable"));
  var worker=new EmailDeliveryWorker(jdbc,tx,addresses,mailer,300);
  worker.sendPending(); worker.sendPending();
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM email_deliveries WHERE recipient_id=? AND state='SENT' AND attempts=1",Integer.class,patient));
  verify(mailer,times(1)).send(eq("patient@example.test"),anyString(),anyString());
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM email_deliveries WHERE recipient_id=? AND state='PENDING' AND attempts=1",Integer.class,doctor));
  for (int i=0;i<4;i++) { jdbc.update("UPDATE email_deliveries SET next_attempt_at=CURRENT_TIMESTAMP WHERE recipient_id=?",doctor); worker.sendPending(); }
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM email_deliveries WHERE recipient_id=? AND state='FAILED' AND attempts=5",Integer.class,doctor));
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE related_appointment_id=?",Integer.class,app));
 }
}
