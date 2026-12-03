package com.medirdv.notification.core;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

@Service
public class NotificationStore {
    private final JdbcTemplate jdbc;
    public NotificationStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Item(UUID notificationId, String type, String title, String message, UUID relatedAppointmentId, OffsetDateTime createdAt, boolean read, OffsetDateTime readAt) {}
    public record Page(List<Item> items, int page, int size, long totalItems) {}
    private static final RowMapper<Item> MAPPER = (rs, n) -> new Item(rs.getObject("notification_id", UUID.class), rs.getString("type"), rs.getString("title"), rs.getString("message"), rs.getObject("related_appointment_id", UUID.class), rs.getObject("created_at", OffsetDateTime.class), rs.getObject("read_at", OffsetDateTime.class) != null, rs.getObject("read_at", OffsetDateTime.class));
    public Page list(UUID user, boolean unreadOnly, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new NotificationException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid pagination.");
        String where = " WHERE recipient_id = ?" + (unreadOnly ? " AND read_at IS NULL" : "");
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM notifications" + where, Long.class, user);
        List<Item> items = jdbc.query("SELECT * FROM notifications" + where + " ORDER BY created_at DESC, notification_id DESC LIMIT ? OFFSET ?", MAPPER, user, size, (long) page * size);
        return new Page(items, page, size, count == null ? 0 : count);
    }
    public Item markRead(UUID user, UUID id) {
        int changed = jdbc.update("UPDATE notifications SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP) WHERE notification_id = ? AND recipient_id = ?", id, user);
        if (changed == 0) throw new NotificationException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Notification not found.");
        return jdbc.queryForObject("SELECT * FROM notifications WHERE notification_id = ? AND recipient_id = ?", MAPPER, id, user);
    }
}
