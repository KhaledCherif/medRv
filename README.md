# mediRdv

A university-scale appointment platform built with Angular, Spring Boot, PostgreSQL, gRPC and SOAP. Notification stores in-app appointment lifecycle events and sends appointment emails; its Gateway and frontend integration is not implemented yet.

## Local application

Install Java 17, Maven, Node.js, and Docker Desktop. From the repository root:

1. Copy `.env.example` to `.env` and fill the placeholders with local-only values. Keep this file private and preserve the encryption keys and database password when restarting existing data.
2. Run `powershell -NoProfile -ExecutionPolicy Bypass -File backend/prepare-local-tls.ps1` once to create the local development certificates. Do not overwrite an existing `.local-tls` directory. If upgrading an existing setup without `notification.p12`, run `powershell -NoProfile -ExecutionPolicy Bypass -File backend/prepare-notification-tls.ps1` once.
3. Run `mvn -DskipTests package` in each of `backend/auth-service`, `backend/profile-service`, `backend/scheduling-service`, `backend/insurance-service`, `backend/appointment-service`, `backend/notification-service`, and `backend/api-gateway`.
4. Run `npm ci` once in `frontend/medirdv-angular`, then `npx ng build --configuration=appointment-integration` from the same directory.
5. From the repository root run `docker compose up -d --build`. Open `http://localhost:14200` in Firefox. Set `FRONTEND_HOST_PORT` in `.env` to use another port; Auth email links use that port too.

`docker compose down` stops the stack while retaining its named database volumes. Do not use `--volumes` if you need the accounts or appointments. The stack keeps one database per service and uses local HTTPS and authenticated gRPC between services. RabbitMQ is internal to Compose and authenticated; its local AMQP connection is not encrypted. See `docs/decisions/appointment-container-integration.md`.

## API documentation

Springdoc generates interactive Swagger UI from Java code. In the local stack, open `https://localhost:18081/swagger-ui.html` for Auth, port `18082` for Profile, `18083` for Scheduling, `18084` for Appointment, or `18085` for Notification. The local self-signed certificates are issued to container names, so a browser will show a certificate warning. These ports bind to localhost only. `/v3/api-docs` provides each generated JSON document. Generated schemas can differ from the reviewed design contracts in `contracts/rest`; Insurance is SOAP-only and is documented in `contracts/soap/insurance`.

## Repository

- `backend/`: Gateway and service source, tests, resources and service-specific guides.
- `frontend/`: Angular application and local web-server configuration.
- `contracts/`: reviewed REST, gRPC, SOAP and event contracts.
- `docs/`: decisions and project documentation.
- `compose.yaml` and `.env`: the local application stack and private configuration. Optional `integration-tests` services provide separate disposable databases.

Never commit credentials, real patient information, tokens or local certificates.

Appointment saves an outbox event with each request, confirmation, decline, cancellation and completion, and retries publishing until the broker confirms routing. Notification stores one record for the patient and one for the doctor, deduplicated by event ID. Repeated consumer failures move the event to the `medirdv.notifications.dead` queue for investigation; automatic replay is not implemented. Appointment emails use the same locally configured Gmail sender as Auth. Email delivery retries up to five times at five-minute intervals; after that it is marked failed for inspection. SMTP can deliver twice if acceptance succeeds but the connection or database update fails before confirmation. Existing in-app notifications are not backfilled with emails.
