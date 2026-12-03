package com.medirdv.notification.core;
import com.medirdv.notification.integration.AppointmentMailer;
import com.medirdv.notification.integration.VerifiedEmailClient;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
@Component
@ConditionalOnProperty(name="notification.email.enabled", havingValue="true")
public class EmailDeliveryWorker {
 private static final Logger log=LoggerFactory.getLogger(EmailDeliveryWorker.class);
 private final JdbcTemplate jdbc; private final TransactionTemplate transactions; private final VerifiedEmailClient addresses; private final AppointmentMailer mailer; private final long retrySeconds;
 public EmailDeliveryWorker(JdbcTemplate jdbc, TransactionTemplate transactions, VerifiedEmailClient addresses, AppointmentMailer mailer, @Value("${notification.email.retry-delay-seconds:300}") long retrySeconds) { this.jdbc=jdbc; this.transactions=transactions; this.addresses=addresses; this.mailer=mailer; this.retrySeconds=retrySeconds; }
 record Delivery(UUID recipient, String title, String message, int attempts) {}
 @Scheduled(fixedDelayString="${notification.email.poll-ms:30000}", initialDelayString="${notification.email.poll-ms:30000}")
 public void sendPending() {
  var ids=jdbc.query("SELECT notification_id FROM email_deliveries WHERE state='PENDING' AND next_attempt_at <= ? ORDER BY next_attempt_at LIMIT 20", (rs,n) -> rs.getObject(1,UUID.class), Timestamp.from(Instant.now()));
  for (UUID id : ids) {
   try { transactions.executeWithoutResult(tx -> deliver(id)); } catch (RuntimeException ex) { log.warn("Email delivery state could not be updated; a later retry will follow"); }
  }
 }
 private void deliver(UUID id) {
  var rows=jdbc.query("SELECT d.recipient_id, n.title, n.message, d.attempts FROM email_deliveries d JOIN notifications n ON n.notification_id=d.notification_id WHERE d.notification_id=? AND d.state='PENDING' AND d.next_attempt_at <= ? FOR UPDATE", (rs,n) -> new Delivery(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getInt(4)),id,Timestamp.from(Instant.now()));
  if (rows.isEmpty()) return;
  var delivery=rows.get(0); Instant now=Instant.now(); int attempts=delivery.attempts()+1;
  try {
   mailer.send(addresses.email(delivery.recipient()), delivery.title(), delivery.message());
   jdbc.update("UPDATE email_deliveries SET state='SENT', attempts=?, last_attempt_at=?, sent_at=? WHERE notification_id=?",attempts,Timestamp.from(now),Timestamp.from(Instant.now()),id);
  } catch (RuntimeException ex) {
   String state=attempts >= 5 ? "FAILED" : "PENDING";
   jdbc.update("UPDATE email_deliveries SET state=?, attempts=?, last_attempt_at=?, next_attempt_at=? WHERE notification_id=?",state,attempts,Timestamp.from(now),Timestamp.from(now.plusSeconds(retrySeconds)),id);
   log.warn("Appointment email delivery failed; state={}",state);
  }
 }
}
