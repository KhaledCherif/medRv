package com.medirdv.auth.api;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
@RestController
class NotificationEmailController {
 private final JdbcTemplate jdbc; private final String secret;
 NotificationEmailController(JdbcTemplate jdbc, @Value("${auth.notification-secret:}") String secret) { this.jdbc = jdbc; this.secret = secret; }
 @GetMapping("/api/v1/internal/users/{userId}/verified-email")
 ResponseEntity<?> email(@PathVariable UUID userId, @RequestHeader(value="Authorization", required=false) String authorization, HttpServletRequest request) {
  try {
   if ((!Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) && !request.isSecure() && !InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()) || secret.getBytes(StandardCharsets.UTF_8).length < 32 || authorization == null || !MessageDigest.isEqual(("Bearer " + secret).getBytes(StandardCharsets.UTF_8), authorization.getBytes(StandardCharsets.UTF_8))) return error(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED");
  } catch (Exception ex) { return error(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED"); }
  var emails = jdbc.query("SELECT email FROM auth_users WHERE user_id = ? AND email_verified = true", (rs,n) -> rs.getString(1), userId);
  if (emails.isEmpty()) return error(HttpStatus.NOT_FOUND,"ACCOUNT_NOT_FOUND");
  return ResponseEntity.ok().header("Cache-Control","no-store").body(Map.of("email",emails.get(0)));
 }
 private ResponseEntity<?> error(HttpStatus status,String code) { return ResponseEntity.status(status).header("Cache-Control","no-store").body(Map.of("code",code,"message","Verified account unavailable.")); }
}
