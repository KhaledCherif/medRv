# Appointment Service

This service implements eligibility checks, booking requests, own-appointment listing, participant-authorized appointment details, and doctor confirm/decline actions. It authenticates the patient via Auth, verifies the doctor, free slot and service date using Scheduling gRPC, and calls Insurance SOAP. The date must match the slot's date in its schedule timezone. An eligibility result is a snapshot, not a reservation or guarantee of reimbursement. A dependency failure returns 503 without inventing an eligibility result. Creating a check does not create an appointment. Cancellation, completion, notifications and Gateway routing remain unimplemented; the frontend's appointment flow remains simulated.

Only the assigned doctor can confirm or decline a pending request. Confirmation books the Scheduling slot; decline releases it. A durable decision is recorded before the gRPC operation and periodically recovered after a failure. Retry an uncertain response with the same idempotency key and payload. Different keys, actions or decline reasons for a previously decided appointment return 409. A decline reason is retained in the decision record; the current Appointment response contract does not expose it. Future lifecycle operations must coordinate with pending decisions. Notifications are not yet sent.

Appointment lists are paginated and optionally filtered by status. Auth identifies patients by user ID. For doctors, Appointment resolves the distinct doctor profile ID through `GET /api/v1/doctors/me`; configure `APPOINTMENT_PROFILE_URL` (default `http://127.0.0.1:8082`). Profile or Auth failures fail closed. Details are restricted to the appointment's patient or assigned doctor. Patient-name lookup is a separate, unimplemented endpoint.

Booking reads the saved Insurance check, verifies its patient, context, expiry and consent, and rechecks the available slot. A durable attempt is inserted before the Scheduling reservation; the slot operation uses a stable key derived from the generated appointment ID. A successful reservation and the pending appointment are reconciled using that attempt. Repeating the same patient-scoped `Idempotency-Key` and payload returns the original appointment; reusing it for different data returns 409. If the response is uncertain or a dependency fails, retry using the **same key and payload**. A 30-second recovery task also retries prepared attempts. If the check has expired by recovery time, the service reconciles the reservation and releases it instead of creating an appointment. Recovery requires both services and their databases to be available again. Attempt and Scheduling operation records have no automatic cleanup yet. No notification is emitted in this increment.

The service owns its PostgreSQL database. The `appointments` table stores contract fields and references to other services as IDs, without cross-service foreign keys. Times are stored as instants.

Create a separate PostgreSQL database and set `APPOINTMENT_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_appointment`), `APPOINTMENT_DB_USER`, and `APPOINTMENT_DB_PASSWORD`. Set `APPOINTMENT_PORT` to override port 8084 and `APPOINTMENT_AUTH_URL` to override the Auth URL (default `http://127.0.0.1:8081`). The server binds to localhost; use appropriate protection before deploying elsewhere. Flyway applies the schema on startup. Run from this directory:

```sh
mvn test
mvn spring-boot:run
```

Health: `http://localhost:8084/actuator/health`. Default tests use an isolated in-memory database. The booking tests can also run against a disposable PostgreSQL database by providing `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`. Contract: `../../contracts/rest/appointment.openapi.yaml`.

For eligibility configure `SCHEDULING_GRPC_SECRET` to match Scheduling, `APPOINTMENT_SCHEDULING_PORT` (default 9093), and `INSURANCE_APPOINTMENT_SECRET` to match Insurance. `APPOINTMENT_INSURANCE_URL` defaults to `http://127.0.0.1:8088/soap/insurance/v1`. Scheduling must run a version that supplies the timezone field. The current gRPC and Insurance shared-secret connections only support local loopback plaintext; do not expose them to other hosts. Never commit secrets.

## Isolated cross-service check

With Docker running, Python 3, Java 17 (`JAVA_HOME`) and Maven installed, first run `mvn -DskipTests package` in each of `backend/auth-service`, `backend/profile-service`, `backend/insurance-service`, `backend/scheduling-service` and `backend/appointment-service`. From the repository root run:

```sh
python backend/appointment-service/scripts/check-local-booking.py
```

The script starts five real services and one disposable PostgreSQL container with separate databases on loopback ports 55437, 19081, 19082, 19083, 19084, 19088 and 19093. It refuses to run if those ports are occupied. It seeds synthetic verified Auth accounts/sessions, a doctor profile and Scheduling slots only in the disposable databases, then checks eligibility, booking, patient and doctor reads, duplicate retry, slot conflict, recovery after an injected Appointment persistence failure, and doctor confirmation and decline. It cleans up its processes and container. It does not exercise email login, Gateway, notifications, browser UI, or recovery after an actual process crash/network timeout.
