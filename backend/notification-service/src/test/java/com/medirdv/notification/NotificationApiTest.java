package com.medirdv.notification;

import com.medirdv.notification.core.NotificationException;
import com.medirdv.notification.integration.NotificationIdentity;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockBean NotificationIdentity identity;
    final UUID user = UUID.fromString("10000000-0000-0000-0000-000000000001");
    final UUID other = UUID.fromString("10000000-0000-0000-0000-000000000002");
    final UUID mine = UUID.fromString("20000000-0000-0000-0000-000000000001");
    final UUID theirs = UUID.fromString("20000000-0000-0000-0000-000000000002");
    @BeforeEach void setup() {
        jdbc.update("DELETE FROM email_deliveries");
        jdbc.update("DELETE FROM notifications");
        jdbc.update("INSERT INTO notifications(notification_id, recipient_id, type, title, message, created_at) VALUES (?, ?, 'APPOINTMENT_REQUESTED', 'Request', 'A request', CURRENT_TIMESTAMP)", mine, user);
        jdbc.update("INSERT INTO notifications(notification_id, recipient_id, type, title, message, created_at) VALUES (?, ?, 'APPOINTMENT_CONFIRMED', 'Confirmation', 'Confirmed', CURRENT_TIMESTAMP)", theirs, other);
        when(identity.requireUser("Bearer test")).thenReturn(user);
        when(identity.requireUser(null)).thenThrow(new NotificationException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required."));
    }
    @Test void listsOnlyOwnNotificationsAndFiltersRead() throws Exception {
        mvc.perform(get("/api/v1/notifications/me").header("Authorization", "Bearer test"))
          .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
          .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].notificationId").value(mine.toString())).andExpect(jsonPath("$.items[0].read").value(false));
        mvc.perform(patch("/api/v1/notifications/{id}/read", mine).header("Authorization", "Bearer test")).andExpect(status().isOk()).andExpect(jsonPath("$.read").value(true));
        mvc.perform(get("/api/v1/notifications/me?unreadOnly=true").header("Authorization", "Bearer test")).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
    }
    @Test void preventsCrossUserAccessAndMarkReadIsIdempotent() throws Exception {
        mvc.perform(patch("/api/v1/notifications/{id}/read", theirs).header("Authorization", "Bearer test")).andExpect(status().isNotFound());
        var first = mvc.perform(patch("/api/v1/notifications/{id}/read", mine).header("Authorization", "Bearer test")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var second = mvc.perform(patch("/api/v1/notifications/{id}/read", mine).header("Authorization", "Bearer test")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertEquals(first, second);
    }
    @Test void swaggerDescribesNotificationOperations() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
          .andExpect(jsonPath("$.paths['/api/v1/notifications/me'].get").exists())
          .andExpect(jsonPath("$.paths['/api/v1/notifications/{id}/read'].patch").exists());
    }
    @Test void rejectsMissingAuthAndInvalidPagination() throws Exception {
        mvc.perform(get("/api/v1/notifications/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/notifications/me?size=101").header("Authorization", "Bearer test")).andExpect(status().isBadRequest());
    }
}
