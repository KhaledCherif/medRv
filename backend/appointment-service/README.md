# Appointment Service

## Code layout

Under `src/main/java/com/medirdv/appointment`, `AppointmentApplication` starts the service, `api/` contains REST controllers, `core/` contains appointment workflows and persistence queries, `integration/` contains the Auth, Profile, Scheduling and Insurance clients, and `config/` contains API documentation configuration. Tests follow the same packages, with application-level tests in the root package. Run `mvn test` to check the service.

This service implements eligibility checks, booking requests, own-appointment listing, participant-authorized appointment details, doctor confirm/decline actions, cancellation, completion and declaration status. It authenticates the patient via Auth, verifies the doctor, free slot and service date using Scheduling gRPC, and calls Insurance SOAP. The date must match the slot's date in its schedule timezone. An eligibility result is a snapshot, not a reservation or guarantee of reimbursement. A dependency failure returns 503 without inventing an eligibility result. Creating a check does not create an appointment. Gateway and frontend integration is available in the separate local integration mode; notifications remain unimplemented.

The assigned doctor can complete a confirmed appointment at or after its start. Completion and a pending declaration task are recorded atomically; the worker submits to Insurance and retries failures with a stable key. A completed appointment does not mean that its declaration was accepted. Patients and assigned doctors can read the declaration status; the endpoint returns 404 until a declaration ID exists. Existing Insurance checks created before migration V4 cannot be declared. See `docs/decisions/insurance-declarations.md` for the SOAP compatibility and recovery limitations.

The patient or assigned doctor may cancel a pending or confirmed appointment. Patients must initiate cancellation at least 24 hours before the start instant; doctors have no such restriction. The service records the cancellation before releasing the slot and recovers interrupted attempts. Retry with the same idempotency key and optional reason. A pending doctor decision blocks cancellation, and a pending cancellation blocks a new doctor decision. Cancellation acceptance is checked when its durable attempt is created, so recovery can finish after the 24-hour boundary. No notification is emitted yet.

Only the assigned doctor can confirm or decline a pending request. Confirmation books the Scheduling slot; decline releases it. A durable decision is recorded before the gRPC operation and periodically recovered after a failure. Retry an uncertain response with the same idempotency key and payload. Different keys, actions or decline reasons for a previously decided appointment return 409. A decline reason is retained in the decision record; the current Appointment response contract does not expose it. Future lifecycle operations must coordinate with pending decisions. Notifications are not yet sent.

Appointment lists are paginated and optionally filtered by status. Auth identifies patients by user ID. For doctors, Appointment resolves the distinct doctor profile ID through `GET /api/v1/doctors/me`; configure `APPOINTMENT_PROFILE_URL` (default `http://127.0.0.1:8082`). Profile or Auth failures fail closed. Details and patient contact lookup are restricted to the appointment's patient or assigned doctor. The separate contact lookup returns only the patient's name and optional phone. Set the same dedicated `PROFILE_APPOINTMENT_SECRET` (at least 32 UTF-8 bytes) on Appointment and Profile. Plaintext is restricted to loopback; container use requires HTTPS and a trusted certificate. Contact failure does not prevent appointment detail retrieval.

An insured booking reads the saved Insurance check, verifies its patient, context, expiry and consent, and rechecks the available slot. For a booking without insurance, the patient explicitly supplies `withoutInsurance: true` and the slot start instant; Scheduling verifies that the slot belongs to the chosen doctor and matches the start instant. A durable attempt is inserted before the Scheduling reservation; the slot operation uses a stable key derived from the generated appointment ID. A successful reservation and the pending appointment are reconciled using that attempt. Repeating the same patient-scoped `Idempotency-Key` and payload returns the original appointment; reusing it for different data returns 409. If the response is uncertain or a dependency fails, retry using the **same key and payload**. A 30-second recovery task also retries prepared attempts. Once an insured check expires, or an uninsured slot reaches its start, recovery reconciles and releases any reservation instead of creating an appointment. Completion of an appointment booked without insurance does not submit a declaration. Recovery requires both services and their databases to be available again. Attempt and Scheduling operation records have no automatic cleanup yet. No notification is emitted in this increment.

The service owns its PostgreSQL database. The `appointments` table stores contract fields and references to other services as IDs, without cross-service foreign keys. Times are stored as instants.

Create a separate PostgreSQL database and set `APPOINTMENT_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_appointment`), `APPOINTMENT_DB_USER`, and `APPOINTMENT_DB_PASSWORD`. Set `APPOINTMENT_PORT` to override port 8084 and `APPOINTMENT_AUTH_URL` to override the Auth URL (default `http://127.0.0.1:8081`). The server binds to localhost; use appropriate protection before deploying elsewhere. Flyway applies the schema on startup. Run from this directory:

```sh
mvn test
mvn spring-boot:run
```

Health: `http://localhost:8084/actuator/health`. Default tests use an isolated in-memory database. The booking tests can also run against a disposable PostgreSQL database by providing `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`. Contract: `../../contracts/rest/appointment.openapi.yaml`.

For eligibility configure `SCHEDULING_GRPC_SECRET` to match Scheduling, `APPOINTMENT_SCHEDULING_PORT` (default 9093), and `INSURANCE_APPOINTMENT_SECRET` to match Insurance. `APPOINTMENT_INSURANCE_URL` defaults to `http://127.0.0.1:8088/soap/insurance/v1`. Scheduling must supply the timezone field. Plaintext gRPC and SOAP remain restricted to loopback; container integration uses TLS and verified certificates. Configure `APPOINTMENT_SCHEDULING_TLS_CA` for Scheduling gRPC. Never commit secrets.

## Isolated cross-service check

With Docker running, Python 3, Java 17 (`JAVA_HOME`) and Maven installed, first run `mvn -DskipTests package` in each of `backend/auth-service`, `backend/profile-service`, `backend/insurance-service`, `backend/scheduling-service` and `backend/appointment-service`. From the repository root run:

```sh
python backend/appointment-service/scripts/check-local-booking.py
```

The script starts five real services and one disposable PostgreSQL container with separate databases on loopback ports 55437, 19081, 19082, 19083, 19084, 19088 and 19093. It refuses to run if those ports are occupied. It seeds synthetic verified Auth accounts/sessions, profiles and Scheduling slots only in the disposable databases, then checks eligibility, booking, participant contact access and missing-phone/profile cases, patient and doctor reads, duplicate retry, slot conflict, recovery after an injected Appointment persistence failure, doctor confirmation and decline, patient/doctor cancellation, completion and declaration status. The synthetic completion test adjusts an appointment start time in the isolated test database. It cleans up its processes and container. It does not exercise email login, Gateway, notifications, browser UI, or recovery after an actual process crash/network timeout.

Request, confirmation, decline, cancellation and completion events are stored in the transactional outbox with their appointment state changes. When `APPOINTMENT_EVENTS_ENABLED=true`, the publisher retries pending events and marks them sent only after RabbitMQ confirms routing. RabbitMQ may redeliver events; Notification deduplicates by event ID.
