# Auth Service

The Auth Service implements registration, email verification and resend, magic-link sign-in, optional authenticator-app MFA, current-user and logout, and exposes `GET /actuator/health`. Accounts start unverified.

Run `mvn test` or `mvn spring-boot:run` from this directory. The default port is 8081 and can be changed with `AUTH_PORT`. Create a separate PostgreSQL database for Auth (default URL `jdbc:postgresql://localhost:5432/medirdv_auth`). Flyway creates the Auth-owned tables on startup.

Open `http://localhost:8081/swagger-ui.html` (or `http://localhost:18081/swagger-ui.html` for the local integration setup) to browse and try Auth operations. Swagger UI loads the reviewed `contracts/rest/auth.openapi.yaml`, copied into the application at build time; update that contract first when changing the API. Protected operations use the UI's Authorize button with an access token. This local Auth documentation is not routed through the Gateway. Avoid sharing tokens or MFA secrets and restrict direct Auth access in deployments.

Set these environment variables before running the service:

- `AUTH_DB_URL`, `AUTH_DB_USER`, `AUTH_DB_PASSWORD`: Auth PostgreSQL connection.
- `AUTH_GMAIL_ADDRESS`, `AUTH_GMAIL_APP_PASSWORD`: Gmail sender and Google app password.
- `AUTH_FRONTEND_URL`: frontend origin, default `http://localhost:4200`.
- `AUTH_VERIFICATION_VALIDITY`: token lifetime as an ISO-8601 duration, default `PT24H`.
- `AUTH_MAGIC_LINK_VALIDITY`: magic-link lifetime, default `PT15M`.
- `AUTH_ACCESS_TOKEN_VALIDITY`: JWT lifetime, default `PT15M`.
- `AUTH_JWT_SECRET`: a random secret of at least 32 UTF-8 bytes, generated and configured outside Git. Use the same secret only for trusted token validators. Magic-link issuance fails if it is missing or too short.
- `AUTH_MFA_ENCRYPTION_KEY`: a separate, random 32-byte key encoded in Base64, configured outside Git. Keep it stable across restarts and backed up securely; loss of this key prevents verification of enrolled authenticators.
- `AUTH_MFA_CHALLENGE_VALIDITY`: challenge lifetime, default `PT5M`.

Never commit real credentials. Registration uses Gmail SMTP with required STARTTLS and bounded timeouts. It returns 202 after email delivery; if sending fails, it returns a generic 500 and rolls back the account and token so registration can be retried. A database failure after SMTP accepts an email may leave a link that cannot be used; there is no delivery queue in this increment. Verification tokens are random and only their SHA-256 hashes are stored. A valid, unexpired token is consumed atomically and marks its account verified; expired, unknown and used tokens return the same generic 400 response.

Resend returns the same accepted response for unknown, verified and unverified accounts. An unverified account can receive at most one verification email per minute, including the original registration email; existing unexpired links remain valid. Failures roll back the newly issued token. Per-account cooldown does not replace Gateway-level IP/abuse rate limiting, which remains to be implemented. Email delivery errors and response timing can still reveal information about eligible accounts. Automated tests have passed with PostgreSQL 16 and mocked mail.

Magic-link requests return `ACCOUNT_NOT_FOUND` for unknown accounts. Unverified accounts receive an accepted response but no sign-in email. Verified accounts receive a short-lived, randomly generated, single-use link; only its hash is stored. SMTP failure rolls back the link. Consumption returns an HS256 JWT for accounts without MFA, or an MFA challenge for accounts with MFA enabled. JWTs contain issuer `medirdv-auth`, account UUID in `sub`, a `roles` array, issued-at, expiry and token ID. The frontend route is `/auth/magic-link`. No refresh token is issued.

Auth records each issued session by token ID, account and expiry; the bearer token itself is not stored. `GET /api/v1/auth/me` verifies signature, issuer, expiry, account and active session, then returns the current account details. `POST /api/v1/auth/logout` revokes that token's session only. The same session check applies to Auth's MFA settings. A revoked, expired, missing or untracked session returns 401; a second device's session is unaffected. Expired session rows are removed opportunistically when a new access token is issued. Requests already in flight may finish after logout.

The initial Gateway routes Auth operations and checks protected sessions using Auth's `GET /api/v1/auth/me`; other service routes are not implemented. Signature validation alone cannot enforce logout. Do not access Auth's database from another service. Tokens issued before session tracking was introduced are not recognized; request a new magic link. See `backend/api-gateway/README.md` for the Gateway's limitations.

To limit account probing, Auth allows at most 10 magic-link requests per remote address per minute. This in-memory limit resets on restart, is per service instance and uses the immediate connection address rather than untrusted forwarded headers. A reverse proxy may cause clients to share a limit; the future Gateway must enforce a trusted, distributed client rate limit. Delivery accepted by SMTP before a subsequent database commit failure can result in an unusable link.

## Isolated PostgreSQL and Gmail integration check

`compose.integration.yaml` starts a separate PostgreSQL 16 instance bound to `127.0.0.1:55432`. Use an ignored project-root `.env.auth-integration` containing `AUTH_TEST_DB_PASSWORD`, `AUTH_JWT_SECRET`, `AUTH_MFA_ENCRYPTION_KEY`, `AUTH_GMAIL_ADDRESS` and `AUTH_GMAIL_APP_PASSWORD`; never commit or share it. Start the database from the repository root with:

```
docker compose --env-file .env.auth-integration -f backend/auth-service/compose.integration.yaml -p medirdv-auth-integration up -d --wait
```

Point Auth at `jdbc:postgresql://localhost:55432/medirdv_auth_integration` using `medirdv_auth_test` and the local test password. The Auth suite has passed against this PostgreSQL setup with mocked mail. The suite deletes Auth test records: **run it only against a dedicated disposable test database**, never against real accounts or a shared database. The database volume persists between starts; changing the local password file alone does not change a password already initialized inside the volume.

For the Gmail check, start Auth on port `18081` with the local Gmail and database values, register the sender's address as a test account, then run `scripts/check-gmail-flow.ps1` in a local PowerShell terminal. Copy each email link and paste it privately at the hidden prompts; never paste the links into chat. The script checks email verification, magic-link sign-in, current-user and logout. If verification has already succeeded, rerun with `-SkipVerification`. The check calls Auth directly because the Gateway is not yet implemented; it does not exercise the Angular frontend or real MFA enrollment.

On 1 December 2026, a local direct-service check using Gmail and PostgreSQL 16 verified registration delivery, email verification and single use, magic-link delivery and single use, current-user lookup, logout, and rejection of the revoked session. On 2 December the user confirmed the real authenticator flow worked through the local frontend and Gateway after the MFA form fix.

## MFA

Authenticated users can obtain a TOTP setup secret and provisioning URI, confirm a six-digit code to enable MFA, check status, and disable it using a current signed-in session plus a valid TOTP code. Setup expires after ten minutes. The secret is encrypted with AES-256-GCM using a fresh nonce and the account ID as associated data; only ciphertext is stored. Code verification accepts the current 30-second window and one adjacent window in either direction. MFA settings attempts are limited to ten per account per minute in memory; the same per-instance limitations described above apply.

For MFA-enabled accounts, consuming a magic link returns a hashed, single-use challenge valid for five minutes. Five failed codes invalidate the challenge; the user then needs a new magic link. No access token is issued before a valid code. Sensitive setup and challenge responses use `Cache-Control: no-store`. Never log secrets, codes, challenge tokens or access tokens.

The agreed recovery direction is a controlled administrator reset after identity verification. **There is no recovery endpoint, admin workflow, or identity-verification procedure implemented yet**. A user who loses their authenticator therefore cannot currently recover access through the app. Agree and implement the controlled reset before depending on MFA for real accounts.
