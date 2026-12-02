# Profile Service

The patient profile increment implements authenticated GET, PUT and PATCH `/api/v1/patients/me` using Profile-owned PostgreSQL data. It checks the bearer session and patient role through Auth's `/api/v1/auth/me`, so revoked sessions are rejected and Auth failures fail closed. Patient IDs come from Auth, never request data. Omitted fields are preserved; insurance numbers are never returned.

Insurance SOAP is not implemented yet: submitting an insurance number returns 503 and saves none of that request. Doctor profiles, discovery and Gateway routing are also pending. The frontend continues to use synthetic Profile data until routing and integration are implemented. Do not expose this service directly to untrusted networks; protect service-to-service traffic in deployment.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

Configure `PROFILE_DB_URL` (default `jdbc:postgresql://localhost:5432/medirdv_profile`), `PROFILE_DB_USER`, `PROFILE_DB_PASSWORD`, and `PROFILE_AUTH_URL` (default `http://localhost:8081`). Create a separate Profile database before starting; Flyway applies its schema on startup. The default port is 8082; set `PROFILE_PORT` to override it. Check `http://localhost:8082/actuator/health`. Tests use an isolated in-memory database and do not require Auth or PostgreSQL.
