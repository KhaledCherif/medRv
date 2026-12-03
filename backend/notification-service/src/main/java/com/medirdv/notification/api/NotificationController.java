package com.medirdv.notification.api;
import com.medirdv.notification.core.NotificationException;
import com.medirdv.notification.core.NotificationStore;
import com.medirdv.notification.integration.NotificationIdentity;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {
    private final NotificationIdentity identity; private final NotificationStore store;
    NotificationController(NotificationIdentity identity, NotificationStore store) { this.identity = identity; this.store = store; }
    @Operation(summary = "List the signed-in user's notifications")
    @GetMapping("/me")
    NotificationStore.Page list(@RequestHeader(value="Authorization", required=false) String auth, @RequestParam(defaultValue="false") boolean unreadOnly, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store"); return store.list(identity.requireUser(auth), unreadOnly, page, size);
    }
    @Operation(summary = "Mark an owned notification as read")
    @PatchMapping("/{id}/read")
    NotificationStore.Item read(@RequestHeader(value="Authorization", required=false) String auth, @PathVariable UUID id, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store"); return store.markRead(identity.requireUser(auth), id);
    }
    @ExceptionHandler(NotificationException.class)
    ResponseEntity<Map<String, String>> error(NotificationException ex) { return ResponseEntity.status(ex.status()).header("Cache-Control", "no-store").body(Map.of("code", ex.code(), "message", ex.getMessage())); }
}
