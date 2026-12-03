package com.medirdv.profile.api;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties="profile.notification-secret=abcdefghijklmnopqrstuvwxyz0123456789")
@AutoConfigureMockMvc
class DoctorAccountControllerTest {
 @Autowired MockMvc mvc; @Autowired JdbcTemplate jdbc;
 @Test void requiresDedicatedSecretAndReturnsOnlyAccountId() throws Exception {
  UUID doctor=UUID.randomUUID(), user=UUID.randomUUID();
  jdbc.update("INSERT INTO doctor_profiles(doctor_id,user_id,display_name,timezone) VALUES (?,?,?,?)",doctor,user,"Doctor","UTC");
  String path="/api/v1/internal/doctors/"+doctor+"/account";
  mvc.perform(get(path)).andExpect(status().isUnauthorized());
  mvc.perform(get(path).header("Authorization","Bearer abcdefghijklmnopqrstuvwxyz0123456789")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.userId").value(user.toString())).andExpect(jsonPath("$.displayName").doesNotExist());
  mvc.perform(get("/api/v1/internal/doctors/"+UUID.randomUUID()+"/account").header("Authorization","Bearer abcdefghijklmnopqrstuvwxyz0123456789")).andExpect(status().isNotFound());
 }
}
