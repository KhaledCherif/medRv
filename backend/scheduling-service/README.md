# Scheduling Service

Scheduling implements authenticated schedule creation, own-schedule listing, replacement and deletion (`POST /api/v1/schedules`, `GET /api/v1/schedules/me`, and `PUT`/`DELETE /api/v1/schedules/{scheduleId}`). It obtains the signed-in doctor's Profile-owned ID through Profile's authenticated `/api/v1/doctors/me`; Profile checks the session with Auth and enforces the doctor role. A missing doctor profile returns `403 PROFILE_REQUIRED`, and an unavailable Profile/Auth dependency fails closed. Protect this service and service-to-service traffic from untrusted networks.

Schedules and slots are stored in Scheduling's own PostgreSQL database. Each submitted slot starts as `FREE`; intervals use UTC instants and the schedule records its IANA timezone. Overlapping intervals return 409, including intervals submitted concurrently. Per-doctor database row locking serializes creation, replacement and deletion; future reservation and other slot-changing operations must use the same lock. Replacement and deletion are restricted to the owner and rejected if any slot is `PENDING` or `BOOKED`. Replacement generates new slot IDs. Adjacent slots are allowed. No idempotency key exists for creation: after an uncertain response, reload the schedule before retrying.

Public `GET /api/v1/doctors/{doctorId}/slots?from=...&to=...` returns future `FREE` slots whose start instant is in the half-open range `[from, to)`, ordered by start time. It returns an empty list when none match, including for an unknown doctor. This is a snapshot, not a reservation. Gateway/frontend routing and gRPC slot reservation are not implemented yet. Scheduling owns slot state; the reviewed contracts are in `contracts/rest/scheduling.openapi.yaml` and `contracts/grpc/scheduling/v1/scheduling.proto`.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

Create a separate Scheduling database and configure `SCHEDULING_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_scheduling`), `SCHEDULING_DB_USER`, `SCHEDULING_DB_PASSWORD`, and `SCHEDULING_PROFILE_URL` (default `http://localhost:8082`). Flyway applies the schema at startup. The default port is 8083; override it with `SCHEDULING_PORT`. Check `http://localhost:8083/actuator/health`. Default tests use an isolated in-memory database; a PostgreSQL-specific concurrency test is enabled with `-Dscheduling.postgres.test=true` and a disposable PostgreSQL datasource supplied using `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`.
