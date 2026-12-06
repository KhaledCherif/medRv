package com.medirdv.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

@Configuration
class GatewayRoutes {
    @Bean
    @Order(1)
    RouterFunction<ServerResponse> schedulingRoutes(@Value("${gateway.scheduling-url}") String url) {
        return proxy("scheduling", path("/api/v1/schedules").or(path("/api/v1/schedules/{id}"))
                .or(path("/api/v1/doctors/{id}/slots")), url, "SCHEDULING_UNAVAILABLE", "Scheduling is temporarily unavailable.");
    }

    @Bean
    @Order(2)
    RouterFunction<ServerResponse> authRoutes(@Value("${gateway.auth-url}") String url) {
        return proxy("auth", path("/api/v1/auth/**"), url, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable.");
    }

    @Bean
    @Order(3)
    RouterFunction<ServerResponse> profileRoutes(@Value("${gateway.profile-url}") String url) {
        return proxy("profile", path("/api/v1/patients/me").or(path("/api/v1/doctors"))
                .or(path("/api/v1/doctors/{id}")).or(path("/api/v1/specialties")),
                url, "PROFILE_UNAVAILABLE", "Profile is temporarily unavailable.");
    }

    @Bean
    @Order(4)
    RouterFunction<ServerResponse> appointmentRoutes(@Value("${gateway.appointment-url}") String url) {
        return proxy("appointment", path("/api/v1/appointments").or(path("/api/v1/appointments/{id}"))
                .or(path("/api/v1/appointments/{id}/{action}")), url, "APPOINTMENT_UNAVAILABLE", "Appointment service is temporarily unavailable.");
    }

    @Bean
    @Order(5)
    RouterFunction<ServerResponse> notificationRoutes(@Value("${gateway.notification-url}") String url) {
        return proxy("notification", path("/api/v1/notifications/me").or(path("/api/v1/notifications/{id}/read")),
                url, "NOTIFICATION_UNAVAILABLE", "Notification service is temporarily unavailable.");
    }

    private RouterFunction<ServerResponse> proxy(String name, RequestPredicate paths, String url, String code, String message) {
        return route(name).route(paths, http()).before(uri(url)).filter((request, next) -> {
            try {
                return next.handle(request);
            } catch (Exception ex) {
                return ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON)
                        .header("Cache-Control", "no-store").body(java.util.Map.of("code", code, "message", message));
            }
        }).build();
    }
}
