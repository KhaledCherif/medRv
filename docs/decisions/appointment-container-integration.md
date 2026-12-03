# Local Appointment container integration

The isolated Compose project runs Auth, Profile, Scheduling, Insurance, Appointment and Gateway, with a separate PostgreSQL volume for each business service. The Gateway is the only published application port (`127.0.0.1:18080`). Angular stays on the host and proxies through the Gateway. RabbitMQ and Notification are not integrated yet; notification data is synthetic.

Internal HTTPS verifies the service DNS name and trust chain. Scheduling gRPC also verifies its server certificate and requires its dedicated bearer secret. Insurance SOAP and Profile contact calls require separate service secrets. The certificates in this setup are self-signed for local development, not deployment credentials. Plaintext for those sensitive calls stays limited to loopback. The local test databases share a development credential and do not provide production isolation.

## Start on Windows

1. Copy `.env.containers.example` to `.env.containers` and replace every placeholder with local values. Keep the existing Gmail address and app password private. Set distinct random secrets of at least 32 UTF-8 bytes, a local TLS password of at least 12 characters, and Base64-encoded 32-byte AES keys for Auth MFA and Profile insurance encryption. Do not print or commit the file. Changing an encryption key after saving data makes that data unreadable.
2. Install Java 17, Maven, Docker Desktop and Node dependencies, and set `JAVA_HOME`. From the repository root run `powershell -NoProfile -ExecutionPolicy Bypass -File backend/prepare-local-tls.ps1`. This creates ignored `.local-tls` files and refuses to overwrite existing certificates. Keep the directory private. The truststore includes Java's normal public CAs so Gmail SMTP continues to work.
3. For each of `backend/auth-service`, `backend/profile-service`, `backend/scheduling-service`, `backend/insurance-service`, `backend/appointment-service`, and `backend/api-gateway`, run `mvn -DskipTests package` in that service directory.
4. From the repository root run `docker compose --env-file .env.containers -f compose.appointment-integration.yaml up -d --build` and wait for startup. Existing local integration databases are not used. Named volumes retain this stack's data across restarts. Do not remove volumes unless their data is no longer needed.
5. In `frontend/medirdv-angular`, run `npm run start:appointment-integration` and open `http://localhost:4200` in Firefox. Sign in with a real test account and use a doctor with a future slot. A new account needs its own profile. Book as a patient, then inspect and confirm as the assigned doctor. Email delivery requires working Gmail configuration; do not share magic links or credentials.

Run `docker compose --env-file .env.containers -f compose.appointment-integration.yaml down` to stop this stack without deleting its databases. When changing the TLS password, keep the existing certificates and password together or deliberately regenerate certificates after backing up the old setup. The default Scheduling gRPC and Insurance SOAP listeners remain loopback-only when TLS is not configured.

## Verification

`backend/appointment-service/scripts/check-container-booking.py` targets only the disposable `medirdv-appointment-check` Compose project, `.env.integration-synthetic` and Gateway port 18090 (`GATEWAY_HOST_PORT=18090`). It seeds synthetic accounts and checks Gateway, HTTPS, eligibility, insured and uninsured gRPC booking, retry, contact, confirmation, uninsured completion and absence of an insurance declaration. It is not a browser or Gmail test. Insured completion and declaration, cancellation, actual process crash, Notifications and browser interaction require their own end-to-end verification.
