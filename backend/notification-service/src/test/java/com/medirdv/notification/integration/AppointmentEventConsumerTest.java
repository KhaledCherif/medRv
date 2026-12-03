package com.medirdv.notification.integration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medirdv.notification.core.AppointmentEventProcessor;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@SpringBootTest
class AppointmentEventConsumerTest {
 @Autowired ObjectMapper json; @Autowired JdbcTemplate jdbc; @Autowired AppointmentEventProcessor processor;
 @MockBean DoctorAccountClient doctors;
 @Test void createsForBothAccountsAndIgnoresDuplicateDelivery() throws Exception {
  UUID event=UUID.randomUUID(), app=UUID.randomUUID(), patient=UUID.randomUUID(), doctor=UUID.randomUUID(), account=UUID.randomUUID(), slot=UUID.randomUUID();
  when(doctors.account(doctor)).thenReturn(account);
  String body="{\"eventId\":\""+event+"\",\"eventType\":\"AppointmentRequested\",\"eventVersion\":1,\"payload\":{\"appointmentId\":\""+app+"\",\"patientId\":\""+patient+"\",\"doctorId\":\""+doctor+"\",\"slotId\":\""+slot+"\",\"status\":\"PENDING_CONFIRMATION\"}}";
  var consumer=new AppointmentEventConsumer(json,doctors,processor);
  consumer.receive(body.getBytes(StandardCharsets.UTF_8)); consumer.receive(body.getBytes(StandardCharsets.UTF_8));
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE related_appointment_id=?",Integer.class,app));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE recipient_id=? AND related_appointment_id=?",Integer.class,account,app));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE recipient_id=? AND related_appointment_id=?",Integer.class,patient,app));
  verify(doctors,times(1)).account(doctor);
 }
}
