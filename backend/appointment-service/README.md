# Appointment Service

This is the initial foundation for epic E-05. It starts a Java 17 / Spring Boot service, runs Flyway migrations against its own PostgreSQL database, and exposes the health endpoint. The `appointments` table stores contract fields and references to other services as IDs, without cross-service foreign keys. Times are stored as instants. Patient identity validation against Auth is prepared for future endpoints. It does not yet implement booking, appointment REST operations, Insurance SOAP, Scheduling gRPC, notifications, or Gateway routing. The frontend's appointment flow remains simulated.

Create a separate PostgreSQL database and set `APPOINTMENT_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_appointment`), `APPOINTMENT_DB_USER`, and `APPOINTMENT_DB_PASSWORD`. Set `APPOINTMENT_PORT` to override port 8084 and `APPOINTMENT_AUTH_URL` to override the Auth URL (default `http://127.0.0.1:8081`). The server binds to localhost; use appropriate protection before deploying elsewhere. Flyway applies the schema on startup. Run from this directory:

```sh
mvn test
mvn spring-boot:run
```

Health: `http://localhost:8084/actuator/health`. Tests use an isolated in-memory database; this does not replace PostgreSQL integration testing. Contract: `../../contracts/rest/appointment.openapi.yaml`.
