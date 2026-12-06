# API Gateway

Spring Cloud Gateway Server MVC routes Auth, Profile, Scheduling, Appointment and Notification REST endpoints. Protected routes check the current session with Auth; each service also enforces its own roles and ownership. The Gateway has no business database.

The local application and ports are described in the root README. For standalone development run `mvn test` and `mvn spring-boot:run`; set `GATEWAY_AUTH_URL`, `GATEWAY_PROFILE_URL`, `GATEWAY_SCHEDULING_URL`, `GATEWAY_APPOINTMENT_URL` and `GATEWAY_NOTIFICATION_URL` to the service addresses. The Gateway forwards authorization and idempotency headers. Access to protected routes fails closed when Auth is unavailable.

The per-instance in-memory rate limit uses the immediate peer address and resets on restart. Trusted proxy addressing and a distributed limit would need additional design for a multi-instance deployment.

## Code layout

Under `src/main/java/com/medirdv/gateway`, `GatewayApplication` starts the application and `GatewayRoutes` defines the Spring Cloud Gateway routes. The shared access filter checks the route, method, rate limit and session before forwarding. The Auth client performs session checks. Run `mvn clean test` to verify the Gateway.
