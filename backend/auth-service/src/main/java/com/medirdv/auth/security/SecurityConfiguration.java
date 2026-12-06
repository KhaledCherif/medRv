package com.medirdv.auth.security;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfiguration {
    @Bean
    @Order(1)
    SecurityFilterChain authenticatedRoutes(HttpSecurity http, JwtDecoder decoder) throws Exception {
        http.securityMatcher("/api/v1/auth/me", "/api/v1/auth/logout",
                        "/api/v1/auth/mfa/status", "/api/v1/auth/mfa/setup",
                        "/api/v1/auth/mfa/enable", "/api/v1/auth/mfa/disable")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(routes -> routes.anyRequest().authenticated())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.decoder(decoder))
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setHeader("Cache-Control", "no-store");
                            response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"Authentication is required.\"}");
                        }));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain publicRoutes(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(routes -> routes.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    JwtDecoder sessionDecoder(@Value("${auth.jwt-secret}") String secret, JdbcTemplate jdbc) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            return token -> { throw new BadJwtException("JWT secret is not configured"); };
        }
        var decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(bytes, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("medirdv-auth"));
        return token -> {
            var jwt = decoder.decode(token);
            try {
                if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) throw new BadJwtException("Expired token");
                UUID userId = UUID.fromString(jwt.getSubject());
                UUID sessionId = UUID.fromString(jwt.getId());
                Integer valid = jdbc.queryForObject("SELECT COUNT(*) FROM access_sessions s JOIN auth_users u ON u.user_id = s.user_id WHERE s.session_id = ? AND s.user_id = ? AND s.revoked_at IS NULL AND s.expires_at > ? AND u.email_verified = true",
                        Integer.class, sessionId, userId, Timestamp.from(Instant.now()));
                if (valid == null || valid != 1) throw new BadJwtException("Invalid session");
                return jwt;
            } catch (IllegalArgumentException | NullPointerException ex) {
                throw new BadJwtException("Invalid session", ex);
            }
        };
    }
}
