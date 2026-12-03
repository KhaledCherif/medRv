# API Gateway

The Gateway routes Auth, Profile, Scheduling and Appointment REST endpoints. Protected routes check the current session with Auth; each service also enforces its own roles and ownership. Notification list and mark-read routes are authenticated and forwarded to Notification Service. The Gateway has no business database.

The local application and ports are described in the root README. For standalone development run `mvn test` and `mvn spring-boot:run`; set `GATEWAY_AUTH_URL`, `GATEWAY_PROFILE_URL`, `GATEWAY_SCHEDULING_URL` and `GATEWAY_APPOINTMENT_URL` to the service addresses. The Gateway forwards authorization and idempotency headers. Access to protected routes fails closed when Auth is unavailable.

The per-instance in-memory rate limit uses the immediate peer address and resets on restart. Trusted proxy addressing and a distributed limit would need additional design for a multi-instance deployment.

## Code layout

Under `src/main/java/com/medirdv/gateway`, `GatewayApplication` starts the application, `controller/` contains the REST routing and session checks, `client/` contains HTTP clients for the downstream services, and `security/` contains the shared rate limiter. Tests under `src/test/java` follow the same package layout; the Gateway HTTP integration test stays in the root package. Run `mvn clean test` to verify the Gateway.
