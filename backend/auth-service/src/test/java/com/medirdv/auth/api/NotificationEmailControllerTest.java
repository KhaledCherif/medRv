package com.medirdv.auth.api;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties="auth.notification-secret=abcdefghijklmnopqrstuvwxyz0123456789")
@AutoConfigureMockMvc
class NotificationEmailControllerTest {
 @Autowired MockMvc mvc; @Autowired JdbcTemplate jdbc;
 @Test void privateLookupRequiresSecretAndVerifiedAccount() throws Exception {
  UUID verified=UUID.randomUUID(), unverified=UUID.randomUUID();
  jdbc.update("INSERT INTO auth_users(user_id,email,role,email_verified,created_at) VALUES (?,?,?,true,CURRENT_TIMESTAMP)",verified,verified+"@example.test","PATIENT");
  jdbc.update("INSERT INTO auth_users(user_id,email,role,email_verified,created_at) VALUES (?,?,?,false,CURRENT_TIMESTAMP)",unverified,unverified+"@example.test","DOCTOR");
  String path="/api/v1/internal/users/"+verified+"/verified-email";
  mvc.perform(get(path)).andExpect(status().isUnauthorized());
  mvc.perform(get(path).header("Authorization","Bearer incorrect")).andExpect(status().isUnauthorized());
  mvc.perform(get(path).header("Authorization","Bearer abcdefghijklmnopqrstuvwxyz0123456789")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.email").value(verified+"@example.test"));
  mvc.perform(get("/api/v1/internal/users/"+unverified+"/verified-email").header("Authorization","Bearer abcdefghijklmnopqrstuvwxyz0123456789")).andExpect(status().isNotFound());
  mvc.perform(get(path).header("Authorization","Bearer abcdefghijklmnopqrstuvwxyz0123456789").with(request -> { request.setRemoteAddr("10.0.0.1"); return request; })).andExpect(status().isUnauthorized());
 }
}
