# API Gateway: Auth integration

This Gateway routes the reviewed Auth REST endpoints, Profile endpoints, Scheduling's own-schedule management and public availability, and Appointment endpoints. Protected routes check the current session with Auth and fail closed if Auth is unavailable. Each service independently enforces role and ownership. Notification routes are not implemented yet.

Set `GATEWAY_APPOINTMENT_URL` (default `http://localhost:8084`) to route Appointment requests. The Gateway forwards the caller's bearer token and idempotency key; Appointment checks authorization and ownership. The isolated container check covers Gateway, booking and confirmation; a real browser journey is still needed. See `docs/decisions/appointment-container-integration.md` for the real frontend integration mode and container setup.

Run `mvn test` and `mvn spring-boot:run`. The default port is 8080; configure `GATEWAY_PORT` and `GATEWAY_AUTH_URL` (default `http://localhost:8081`) as needed. For a local integration, set `SERVER_ADDRESS=127.0.0.1`, `GATEWAY_PORT=18080`, and `GATEWAY_AUTH_URL=http://127.0.0.1:18081`. Never expose Auth directly to untrusted clients in a deployment.

The gateway applies an in-memory limit of 60 requests per minute per immediate peer address. Limits reset on restart, are per instance, and do not trust forwarded headers; clients behind a proxy share a limit. Auth also has its own magic-link and MFA limits. Trusted client addressing and distributed limiting must be designed before multi-instance or reverse-proxy deployment.

For protected Auth operations the Gateway calls `/api/v1/auth/me` with the bearer token before forwarding. A revoked or invalid session is rejected, and an Auth failure returns 503. `/me` itself is forwarded directly to Auth for validation. Logout does not interrupt requests already in flight. Additional service routes must enforce the same revocation-aware check and role/ownership requirements when implemented; a JWT signature alone is insufficient.

Use the frontend's `npm run start:auth-integration` to proxy Auth calls through this Gateway. This local mode uses real Auth only; all other frontend service data is synthetic. It is not an end-to-end implementation of the other services.

For real patient profiles, set `GATEWAY_PROFILE_URL` (default `http://localhost:8082`) and use the separate `npm run start:profile-integration` frontend mode. See `backend/profile-service/README.md` for the isolated database and startup steps.

For real schedules and availability, set `GATEWAY_SCHEDULING_URL` (default `http://localhost:8083`) and use `npm run start:scheduling-integration`. See `backend/scheduling-service/README.md` for the isolated database and startup steps. Appointment data remains synthetic and booking from real slots is disabled.

For the local test setup described in the Auth README, start the isolated database first. In a PowerShell terminal at the repository root, load the ignored configuration and start Auth:

```powershell
$config = @{}
Get-Content .env.auth-integration | ForEach-Object {
  if ($_ -match '^([^=]+)=(.*)$') { $config[$matches[1]] = $matches[2] }
}
$env:AUTH_GMAIL_ADDRESS = $config['AUTH_GMAIL_ADDRESS']
$env:AUTH_GMAIL_APP_PASSWORD = $config['AUTH_GMAIL_APP_PASSWORD']
$env:AUTH_JWT_SECRET = $config['AUTH_JWT_SECRET']
$env:AUTH_MFA_ENCRYPTION_KEY = $config['AUTH_MFA_ENCRYPTION_KEY']
$env:AUTH_DB_PASSWORD = $config['AUTH_TEST_DB_PASSWORD']
$env:AUTH_DB_USER = 'medirdv_auth_test'
$env:AUTH_DB_URL = 'jdbc:postgresql://localhost:55432/medirdv_auth_integration'
$env:AUTH_PORT = '18081'
$env:SERVER_ADDRESS = '127.0.0.1'
Set-Location backend/auth-service
mvn spring-boot:run
```

In a second terminal at the repository root, run the Gateway:

```powershell
$env:SERVER_ADDRESS = '127.0.0.1'
$env:GATEWAY_PORT = '18080'
$env:GATEWAY_AUTH_URL = 'http://127.0.0.1:18081'
Set-Location backend/api-gateway
mvn spring-boot:run
```

In a third terminal run `npm run start:auth-integration` from `frontend/medirdv-angular` and open `http://localhost:4200`. Keep credentials and email links private. On 2 December 2026 local HTTP checks through the Angular dev proxy, Gateway and real Auth verified unknown-account handling, sign-in with a Gmail link, current-user, MFA status, logout, session revocation and one-time link reuse. These HTTP checks did not exercise the browser UI or real MFA enrollment.
