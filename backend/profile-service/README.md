# Profile Service

## Code layout

Under `src/main/java/com/medirdv/profile`, `ProfileServiceApplication` starts the service; `api/` contains REST controllers; `core/` contains patient and doctor profile workflows; `integration/` contains Auth and Insurance clients; `security/` contains insurance-number encryption; and `config/` contains API documentation configuration. Flyway's Java migration remains in `src/main/java/db/migration`, and tests follow the same package layout. Run `mvn clean test` to check the service.

Appointment can retrieve a patient's name and optional phone through the internal contact endpoint after it has checked appointment participation. Configure the same dedicated `PROFILE_APPOINTMENT_SECRET` (at least 32 UTF-8 bytes) on both services. Plaintext is accepted from the local Docker network when MEDIRDV_LOCAL_PLAINTEXT is enabled and the endpoint is not exposed by Gateway. Never commit the secret.

The patient profile increment implements authenticated GET, PUT and PATCH `/api/v1/patients/me` using Profile-owned PostgreSQL data. It checks the bearer session and patient role through Auth's `/api/v1/auth/me`, so revoked sessions are rejected and Auth failures fail closed. Patient IDs come from Auth, never request data. Omitted fields are preserved; the saved insurance number is returned only to the authenticated patient owning the profile, with no-store headers.

Doctor own-profile GET and PUT, the public specialties catalog, and public doctor search and detail are implemented in Profile and routed through Gateway. The service derives ownership and role from Auth, keeps a separate doctor profile ID, preserves omitted optional fields, and validates specialties against a small seeded catalog. Search filters by case-insensitive name and specialty, with stable name/ID ordering and pagination; it lists created doctor profiles without an approval workflow. Search results exclude phone and Auth user IDs; the reviewed detail contract includes the doctor's phone.

When an insurance number is submitted, Profile verifies it over the Insurance SOAP service before saving any changes. It returns 422 for inactive or unknown membership and 503 for technical failures; no fields are saved on failure. Verified numbers are encrypted with AES-256-GCM; omitted insurance fields preserve existing values. Set `INSURANCE_SHARED_SECRET` to the same value as Insurance and `PROFILE_INSURANCE_ENCRYPTION_KEY` to a base64-encoded random 32-byte key. Keep and back up the key outside Git: losing it makes encrypted numbers unrecoverable and profiles containing them unavailable. The local Docker stack uses authenticated HTTP for the SOAP call.

Insurance now requires its own PostgreSQL database even for membership verification; start it using `backend/insurance-service/README.md` before submitting insurance numbers.

An exact, case-sensitive insurance number can belong to only one patient. A domain-separated HMAC fingerprint and a database unique constraint enforce this even for simultaneous requests. A conflict returns 409 `INSURANCE_NUMBER_IN_USE` and saves no fields. Replacing a number releases the old one. Flyway migration V4 backfills fingerprints for existing encrypted numbers using `PROFILE_INSURANCE_ENCRYPTION_KEY`; keep the existing key when upgrading. If duplicate numbers already exist, the PostgreSQL migration fails and rolls back: resolve the duplicate ownership before retrying. Changing the key requires a planned re-encryption and fingerprint migration; merely replacing it is unsupported.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

Configure `PROFILE_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_profile`), `PROFILE_DB_USER`, `PROFILE_DB_PASSWORD`, and `PROFILE_AUTH_URL` (default `http://localhost:8081`). Create a separate Profile database before starting; Flyway applies its schema on startup. The default port is 8082; set `PROFILE_PORT` to override it. Check `http://localhost:8082/actuator/health`. Tests use an isolated in-memory database and do not require Auth or PostgreSQL.

## Local integration testing

Use the unified application setup in the root README for browser integration. For a separate disposable database run docker compose --profile integration-tests up -d profile-test-db; connect on port 55433 with database medirdv_profile_integration, user medirdv_profile_test, and LOCAL_DB_PASSWORD from .env. Never run destructive tests against application data.
