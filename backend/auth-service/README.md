# Auth Service

## Code layout

Under `src/main/java/com/medirdv/auth`, `AuthServiceApplication` starts the service; `api/` contains REST controllers and their error handlers; `workflow/` contains account, session, magic-link and MFA workflows; `security/` contains TOTP, encryption and rate-limiting helpers; `mail/` handles email delivery; `error/` contains shared exceptions; and `config/` contains API documentation configuration. Tests follow the same package structure, with application-level tests at the root. Run `mvn clean test` to check the service.

The Auth Service implements registration, email verification and resend, magic-link sign-in, optional authenticator-app MFA, current-user and logout, and exposes `GET /actuator/health`. Accounts start unverified.

Run `mvn test` or `mvn spring-boot:run` from this directory. The default port is 8081 and can be changed with `AUTH_PORT`. Create a separate PostgreSQL database for Auth (default URL `jdbc:postgresql://localhost:5432/medirdv_auth`). Flyway creates the Auth-owned tables on startup.

Open `http://localhost:8081/swagger-ui.html` (or `http://localhost:18081/swagger-ui.html` for a direct local integration) to browse and try the Springdoc-generated API; its JSON is at `/v3/api-docs`. The reviewed contract remains `contracts/rest/auth.openapi.yaml`. Generated descriptions and schemas may differ from the design contract. This documentation is not routed through the Gateway. Avoid sharing tokens or MFA secrets and restrict direct service access in deployments.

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

The Gateway routes Auth and other implemented REST services, checking protected sessions using Auth's `GET /api/v1/auth/me`. Signature validation alone cannot enforce logout. Do not access Auth's database from another service. Tokens issued before session tracking was introduced are not recognized; request a new magic link. See `backend/api-gateway/README.md` for the Gateway's limitations.

To limit account probing, Auth allows at most 10 magic-link requests per remote address per minute. This in-memory limit resets on restart, is per service instance and uses the immediate connection address rather than untrusted forwarded headers. A reverse proxy may cause clients to share a limit; the future Gateway must enforce a trusted, distributed client rate limit. Delivery accepted by SMTP before a subsequent database commit failure can result in an unusable link.

## Isolated PostgreSQL testing

From the repository root, start the disposable database with docker compose --profile integration-tests up -d auth-test-db. It listens on port 55432, uses database medirdv_auth_integration, user medirdv_auth_test and LOCAL_DB_PASSWORD from .env. Run destructive tests only against disposable databases. For the application and Gmail setup see the root README.

To manually check Gmail sign-in through the running Gateway, configure the Gmail sender and app password in the root `.env`, register that address as a disposable test account, and run `powershell -NoProfile -ExecutionPolicy Bypass -File backend/auth-service/scripts/check-gmail-flow.ps1`. Paste the verification and sign-in links only into the hidden prompts. Use `-SkipVerification` if the account is already verified. This check requires an account without MFA, sends a real sign-in email, and revokes the session it creates. It does not test the browser or MFA. Do not share links, tokens, or credentials.

## Spring Security

Spring Security authenticates the current-user, logout and MFA settings endpoints with the existing signed JWT. It also checks the associated active database session and verified account on every request, so logout revokes access immediately. Registration, verification, magic-link and MFA challenge endpoints remain public. The private Notification email lookup uses its dedicated service credential.

## MFA

Authenticated users can obtain a TOTP setup secret and provisioning URI, confirm a six-digit code to enable MFA, check status, and disable it using a current signed-in session plus a valid TOTP code. Setup expires after ten minutes. The secret is encrypted with AES-256-GCM using a fresh nonce and the account ID as associated data; only ciphertext is stored. Code verification accepts the current 30-second window and one adjacent window in either direction. MFA settings attempts are limited to ten per account per minute in memory; the same per-instance limitations described above apply.

For MFA-enabled accounts, consuming a magic link returns a hashed, single-use challenge valid for five minutes. Five failed codes invalidate the challenge; the user then needs a new magic link. No access token is issued before a valid code. Sensitive setup and challenge responses use `Cache-Control: no-store`. Never log secrets, codes, challenge tokens or access tokens.

The agreed recovery direction is a controlled administrator reset after identity verification. **There is no recovery endpoint, admin workflow, or identity-verification procedure implemented yet**. A user who loses their authenticator therefore cannot currently recover access through the app. Agree and implement the controlled reset before depending on MFA for real accounts.

Notification Service may look up a verified account email through the private `/api/v1/internal/users/{userId}/verified-email` endpoint using the dedicated `AUTH_NOTIFICATION_SECRET`. It is not exposed by the Gateway and uses HTTP on the local Docker network.
