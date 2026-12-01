# Auth Service

The Auth Service implements registration (`POST /api/v1/auth/register`) and exposes `GET /actuator/health`. Accounts start unverified; the verification endpoint and all sign-in and MFA operations are not implemented yet.

Run `mvn test` or `mvn spring-boot:run` from this directory. The default port is 8081 and can be changed with `AUTH_PORT`. Create a separate PostgreSQL database for Auth (default URL `jdbc:postgresql://localhost:5432/medirdv_auth`). Flyway creates the Auth-owned tables on startup.

Set these environment variables before running the service:

- `AUTH_DB_URL`, `AUTH_DB_USER`, `AUTH_DB_PASSWORD`: Auth PostgreSQL connection.
- `AUTH_GMAIL_ADDRESS`, `AUTH_GMAIL_APP_PASSWORD`: Gmail sender and Google app password.
- `AUTH_FRONTEND_URL`: frontend origin, default `http://localhost:4200`.
- `AUTH_VERIFICATION_VALIDITY`: token lifetime as an ISO-8601 duration, default `PT24H`.

Never commit real credentials. Registration uses Gmail SMTP with required STARTTLS and bounded timeouts. It returns 202 after email delivery; if sending fails, it returns a generic 500 and rolls back the account and token so registration can be retried. A database failure after SMTP accepts an email may leave a link that cannot be used; there is no delivery queue in this increment. Verification tokens are random and only their SHA-256 hashes are stored. The next increment implements validation and consumption. Real Gmail and PostgreSQL have not been verified by the automated tests, which use an in-memory database and mock mail.
