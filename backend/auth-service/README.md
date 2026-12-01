# Auth Service

The Auth Service implements registration, email verification and resend, magic-link request and consumption, and exposes `GET /actuator/health`. Accounts start unverified. MFA, current-user and logout operations are not implemented yet.

Run `mvn test` or `mvn spring-boot:run` from this directory. The default port is 8081 and can be changed with `AUTH_PORT`. Create a separate PostgreSQL database for Auth (default URL `jdbc:postgresql://localhost:5432/medirdv_auth`). Flyway creates the Auth-owned tables on startup.

Set these environment variables before running the service:

- `AUTH_DB_URL`, `AUTH_DB_USER`, `AUTH_DB_PASSWORD`: Auth PostgreSQL connection.
- `AUTH_GMAIL_ADDRESS`, `AUTH_GMAIL_APP_PASSWORD`: Gmail sender and Google app password.
- `AUTH_FRONTEND_URL`: frontend origin, default `http://localhost:4200`.
- `AUTH_VERIFICATION_VALIDITY`: token lifetime as an ISO-8601 duration, default `PT24H`.
- `AUTH_MAGIC_LINK_VALIDITY`: magic-link lifetime, default `PT15M`.
- `AUTH_ACCESS_TOKEN_VALIDITY`: JWT lifetime, default `PT15M`.
- `AUTH_JWT_SECRET`: a random secret of at least 32 UTF-8 bytes, generated and configured outside Git. Use the same secret only for trusted token validators. Magic-link issuance fails if it is missing or too short.

Never commit real credentials. Registration uses Gmail SMTP with required STARTTLS and bounded timeouts. It returns 202 after email delivery; if sending fails, it returns a generic 500 and rolls back the account and token so registration can be retried. A database failure after SMTP accepts an email may leave a link that cannot be used; there is no delivery queue in this increment. Verification tokens are random and only their SHA-256 hashes are stored. A valid, unexpired token is consumed atomically and marks its account verified; expired, unknown and used tokens return the same generic 400 response.

Resend returns the same accepted response for unknown, verified and unverified accounts. An unverified account can receive at most one verification email per minute, including the original registration email; existing unexpired links remain valid. Failures roll back the newly issued token. Per-account cooldown does not replace Gateway-level IP/abuse rate limiting, which remains to be implemented. Email delivery errors and response timing can still reveal information about eligible accounts. Real Gmail and PostgreSQL have not been verified by the automated tests, which use an in-memory database and mock mail.

Magic-link requests return `ACCOUNT_NOT_FOUND` for unknown accounts. Unverified accounts receive an accepted response but no sign-in email. Verified accounts receive a short-lived, randomly generated, single-use link; only its hash is stored. SMTP failure rolls back the link. Consumption returns an HS256 JWT with issuer `medirdv-auth`, account UUID in `sub`, a `roles` array, issued-at, expiry and token ID. The frontend route is `/auth/magic-link`. No refresh token is issued. MFA challenge and JWT revocation/logout are not implemented; no account can enroll in MFA yet. The Gateway and other consumers must agree on JWT validation and revocation before protected integration.

To limit account probing, Auth allows at most 10 magic-link requests per remote address per minute. This in-memory limit resets on restart, is per service instance and uses the immediate connection address rather than untrusted forwarded headers. A reverse proxy may cause clients to share a limit; the future Gateway must enforce a trusted, distributed client rate limit. Delivery accepted by SMTP before a subsequent database commit failure can result in an unusable link. The service is not yet tested against a real PostgreSQL server or Gmail account.
