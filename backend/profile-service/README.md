# Profile Service

Appointment can retrieve a patient's name and optional phone through the internal contact endpoint after it has checked appointment participation. Configure the same dedicated `PROFILE_APPOINTMENT_SECRET` (at least 32 UTF-8 bytes) on both services. The endpoint accepts only loopback connections and is not exposed by Gateway. Cross-host use requires encrypted transport and service identity; never commit the secret.

The patient profile increment implements authenticated GET, PUT and PATCH `/api/v1/patients/me` using Profile-owned PostgreSQL data. It checks the bearer session and patient role through Auth's `/api/v1/auth/me`, so revoked sessions are rejected and Auth failures fail closed. Patient IDs come from Auth, never request data. Omitted fields are preserved; the saved insurance number is returned only to the authenticated patient owning the profile, with no-store headers.

Doctor own-profile GET and PUT, the public specialties catalog, and public doctor search and detail are implemented in Profile and routed through Gateway. The service derives ownership and role from Auth, keeps a separate doctor profile ID, preserves omitted optional fields, and validates specialties against a small seeded catalog. Search filters by case-insensitive name and specialty, with stable name/ID ordering and pagination; it lists created doctor profiles without an approval workflow. Search results exclude phone and Auth user IDs; the reviewed detail contract includes the doctor's phone.

When an insurance number is submitted, Profile verifies it over the local Insurance SOAP service before saving any changes. It returns 422 for inactive or unknown membership and 503 for technical failures; no fields are saved on failure. Verified numbers are encrypted with AES-256-GCM; omitted insurance fields preserve existing values. Set `INSURANCE_SHARED_SECRET` to the same value as Insurance and `PROFILE_INSURANCE_ENCRYPTION_KEY` to a base64-encoded random 32-byte key. Keep and back up the key outside Git: losing it makes encrypted numbers unrecoverable and profiles containing them unavailable. This local HTTP integration is loopback-only and must not be used across hosts without an encrypted transport design.

Insurance now requires its own PostgreSQL database even for membership verification; start it using `backend/insurance-service/README.md` before submitting insurance numbers.

An exact, case-sensitive insurance number can belong to only one patient. A domain-separated HMAC fingerprint and a database unique constraint enforce this even for simultaneous requests. A conflict returns 409 `INSURANCE_NUMBER_IN_USE` and saves no fields. Replacing a number releases the old one. Flyway migration V4 backfills fingerprints for existing encrypted numbers using `PROFILE_INSURANCE_ENCRYPTION_KEY`; keep the existing key when upgrading. If duplicate numbers already exist, the PostgreSQL migration fails and rolls back: resolve the duplicate ownership before retrying. Changing the key requires a planned re-encryption and fingerprint migration; merely replacing it is unsupported.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

Configure `PROFILE_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_profile`), `PROFILE_DB_USER`, `PROFILE_DB_PASSWORD`, and `PROFILE_AUTH_URL` (default `http://localhost:8081`). Create a separate Profile database before starting; Flyway applies its schema on startup. The default port is 8082; set `PROFILE_PORT` to override it. Check `http://localhost:8082/actuator/health`. Tests use an isolated in-memory database and do not require Auth or PostgreSQL.

## Local Auth and patient Profile integration

Use synthetic profile details. Prepare the ignored `.env.auth-integration` and start Auth and its database as described in the Auth and Gateway READMEs. Create an ignored `.env.profile-integration` in the repository root containing `PROFILE_TEST_DB_PASSWORD=<a unique local password>`; never commit it. From the repository root:

```powershell
docker compose --env-file .env.profile-integration -f backend/profile-service/compose.integration.yaml up -d --wait
```

In a separate PowerShell terminal at the repository root, start Profile:

```powershell
$line = Get-Content .env.profile-integration | Select-Object -First 1
$env:PROFILE_DB_PASSWORD = $line.Substring($line.IndexOf('=') + 1)
$env:PROFILE_DB_USER = 'medirdv_profile_test'
$env:PROFILE_DB_URL = 'jdbc:postgresql://127.0.0.1:55433/medirdv_profile_integration'
$env:PROFILE_AUTH_URL = 'http://127.0.0.1:18081'
$env:PROFILE_PORT = '18082'
$env:SERVER_ADDRESS = '127.0.0.1'
Set-Location backend/profile-service
mvn spring-boot:run
```

Start Gateway as in its README, also setting `$env:GATEWAY_PROFILE_URL = 'http://127.0.0.1:18082'`. In another terminal, from `frontend/medirdv-angular`, run `npm run start:profile-integration` and open `http://localhost:4200` in Firefox. Sign in as a patient, create or edit the profile without an insurance number, and refresh the page to verify persistence. A doctor can similarly create or edit a profile and select specialties, then find it in public doctor search. Scheduling is unavailable in this mode; other frontend data remains synthetic. Changing the Profile database password after initialization does not change the existing volume's password.

The local HTTP path Gateway → Profile → PostgreSQL was checked for patients and doctors using synthetic Auth and profile data. The user verified the patient browser flow with real Auth; the corresponding doctor browser flow still needs verification.
