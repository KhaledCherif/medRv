# Appointment Service

This service implements `POST /api/v1/appointments/eligibility-checks`. It authenticates the patient via Auth, verifies the doctor, free slot and service date using Scheduling gRPC, and calls Insurance SOAP. The date must match the slot's date in its schedule timezone. An eligibility result is a snapshot, not a reservation or guarantee of reimbursement. A dependency failure returns 503 without inventing a result; requests are not retried automatically. This does not create an appointment. Booking, lifecycle, notifications and Gateway routing remain unimplemented; the frontend's appointment flow remains simulated.

The internal booking eligibility verification reads the saved Insurance check, verifies its patient, context, expiry and consent, and rechecks the available slot. It is tested but not yet wired to a booking endpoint or slot reservation. A reservation recovery strategy is still needed to handle timeouts after Scheduling commits.

The service owns its PostgreSQL database. The `appointments` table stores contract fields and references to other services as IDs, without cross-service foreign keys. Times are stored as instants.

Create a separate PostgreSQL database and set `APPOINTMENT_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_appointment`), `APPOINTMENT_DB_USER`, and `APPOINTMENT_DB_PASSWORD`. Set `APPOINTMENT_PORT` to override port 8084 and `APPOINTMENT_AUTH_URL` to override the Auth URL (default `http://127.0.0.1:8081`). The server binds to localhost; use appropriate protection before deploying elsewhere. Flyway applies the schema on startup. Run from this directory:

```sh
mvn test
mvn spring-boot:run
```

Health: `http://localhost:8084/actuator/health`. Tests use an isolated in-memory database; this does not replace PostgreSQL integration testing. Contract: `../../contracts/rest/appointment.openapi.yaml`.

For eligibility configure `SCHEDULING_GRPC_SECRET` to match Scheduling, `APPOINTMENT_SCHEDULING_PORT` (default 9093), and `INSURANCE_APPOINTMENT_SECRET` to match Insurance. `APPOINTMENT_INSURANCE_URL` defaults to `http://127.0.0.1:8088/soap/insurance/v1`. Scheduling must run a version that supplies the timezone field. The current gRPC and Insurance shared-secret connections only support local loopback plaintext; do not expose them to other hosts. Never commit secrets.
