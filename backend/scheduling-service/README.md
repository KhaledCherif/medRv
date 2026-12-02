# Scheduling Service

Scheduling implements authenticated schedule creation, own-schedule listing, replacement and deletion (`POST /api/v1/schedules`, `GET /api/v1/schedules/me`, and `PUT`/`DELETE /api/v1/schedules/{scheduleId}`). It obtains the signed-in doctor's Profile-owned ID through Profile's authenticated `/api/v1/doctors/me`; Profile checks the session with Auth and enforces the doctor role. A missing doctor profile returns `403 PROFILE_REQUIRED`, and an unavailable Profile/Auth dependency fails closed. Protect this service and service-to-service traffic from untrusted networks.

Schedules and slots are stored in Scheduling's own PostgreSQL database. Each submitted slot starts as `FREE`; intervals use UTC instants and the schedule records its IANA timezone. On creation or replacement, every slot must start strictly after server time; existing past schedules remain listed and can be deleted if otherwise permitted. Overlapping intervals return 409, including intervals submitted concurrently. Per-doctor database row locking serializes creation, replacement and deletion; future reservation and other slot-changing operations must use the same lock. Replacement and deletion are restricted to the owner and rejected if any slot is `PENDING` or `BOOKED`. Replacement generates new slot IDs. Adjacent slots are allowed. No idempotency key exists for creation: after an uncertain response, reload the schedule before retrying.

The frontend may generate these explicit slots from work periods and consultation duration. Scheduling validates the resulting intervals; it does not store those input periods or the chosen duration.

Public `GET /api/v1/doctors/{doctorId}/slots?from=...&to=...` returns future `FREE` slots whose start instant is in the half-open range `[from, to)`, ordered by start time. It returns an empty list when none match, including for an unknown doctor. This is a snapshot, not a reservation. The Gateway routes schedule management and availability. Scheduling owns slot state; the reviewed contracts are in `contracts/rest/scheduling.openapi.yaml` and `contracts/grpc/scheduling/v1/scheduling.proto`.

## Internal gRPC

The service implements the reviewed availability, reserve, confirm and release RPCs. The gRPC availability response includes each slot's schedule timezone so Appointment can validate the insurance service date. Reservation changes `FREE` to `PENDING`, confirmation changes `PENDING` to `BOOKED`, and release returns a matching appointment's pending or booked slot to `FREE`. Only future slots can be reserved. An appointment cannot hold multiple slots. Same-operation retries with the same key and request return the stored outcome (`ALREADY_APPLIED` for a successful prior call); reusing the key for different data returns `IDEMPOTENCY_CONFLICT`. Outcomes, including unsuccessful ones, are stored, so a new attempt after a business failure requires a new key. Operation and appointment lock records are currently retained without automatic cleanup. Do not include personal information in idempotency keys or release reason codes.

The gRPC listener is **disabled by default**. For local integration only, set `SCHEDULING_GRPC_ENABLED=true`, a unique `SCHEDULING_GRPC_SECRET` of at least 32 UTF-8 bytes, and optionally `SCHEDULING_GRPC_PORT` (default `9093`). The caller supplies `authorization: Bearer <secret>` as gRPC metadata. A missing or incorrect secret is rejected. The listener binds only to `127.0.0.1` and uses plaintext for local testing; it is not suitable for cross-host or container deployment. Before exposing it to another host, agree on authenticated encrypted service-to-service transport and configure that separately. Never commit the secret.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

Create a separate Scheduling database and configure `SCHEDULING_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_scheduling`), `SCHEDULING_DB_USER`, `SCHEDULING_DB_PASSWORD`, and `SCHEDULING_PROFILE_URL` (default `http://localhost:8082`). Flyway applies the schema at startup. The default port is 8083; override it with `SCHEDULING_PORT`. Check `http://localhost:8083/actuator/health`. Default tests use an isolated in-memory database; a PostgreSQL-specific concurrency test is enabled with `-Dscheduling.postgres.test=true` and a disposable PostgreSQL datasource supplied using `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`.

## Local browser integration

Start Auth, Profile and their databases as described in `backend/profile-service/README.md`. Create an ignored `.env.scheduling-integration` in the repository root containing `SCHEDULING_TEST_DB_PASSWORD=<a unique local password>`. From the repository root:

```powershell
docker compose --env-file .env.scheduling-integration -f backend/scheduling-service/compose.integration.yaml up -d --wait
```

In a separate PowerShell terminal at the repository root:

```powershell
$line = Get-Content .env.scheduling-integration | Select-Object -First 1
$env:SCHEDULING_DB_PASSWORD = $line.Substring($line.IndexOf('=') + 1)
$env:SCHEDULING_DB_USER = 'medirdv_scheduling_test'
$env:SCHEDULING_DB_URL = 'jdbc:postgresql://127.0.0.1:55434/medirdv_scheduling_integration'
$env:SCHEDULING_PROFILE_URL = 'http://127.0.0.1:18082'
$env:SCHEDULING_PORT = '18083'
$env:SERVER_ADDRESS = '127.0.0.1'
Set-Location backend/scheduling-service
mvn spring-boot:run
```

Start Gateway with `GATEWAY_SCHEDULING_URL=http://127.0.0.1:18083`, along with the Auth and Profile URLs described in their READMEs. From `frontend/medirdv-angular`, run `npm run start:scheduling-integration` and open `http://localhost:4200`. Sign in with a doctor account that has a Profile, create or edit future slots in the doctor schedule, and view the doctor in public search. Real slot booking is disabled because Appointment Service is not yet available. Do not commit local env files; use synthetic test information.
