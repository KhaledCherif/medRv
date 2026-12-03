# mediRdv

A university-scale appointment platform built with Angular, Spring Boot, PostgreSQL, gRPC and SOAP. Notification stores in-app appointment lifecycle events and sends appointment emails; users can view and mark notifications as read through the Gateway.

For a service overview and complete demonstration, see [projectDoc.md](projectDoc.md).

## Local application

Install Docker Desktop with the Compose plugin and Git. No host Java, Maven, Node.js or PowerShell is needed to build or run the stack. From the repository root:

1. Copy `.env.example` to `.env` (`copy .env.example .env` in Windows PowerShell, or `cp .env.example .env` on macOS/Linux). Replace every placeholder. Use a Gmail address and Google app password belonging to the person running the stack; keep `.env` private.
2. Generate a different random value for each password or secret. This Docker-only command prints one random 32-byte base64 value; run it again for every value you need:

   ```sh
   docker run --rm --entrypoint sh eclipse-temurin:17-jre -c "head -c 32 /dev/urandom | base64"
   ```

   Both `AUTH_MFA_ENCRYPTION_KEY` and `PROFILE_INSURANCE_ENCRYPTION_KEY` must each be a separate base64-encoded 32-byte value. `LOCAL_TLS_PASSWORD` must contain at least 12 characters. All other secrets must meet the lengths indicated in `.env.example`. Preserve the database password and encryption keys for the lifetime of the corresponding data volumes.
3. Run `docker compose up -d --build`. On the first run Docker downloads build images and dependencies, builds each service and Angular from source, and creates local development certificates in a private named volume. This may take several minutes. Check `docker compose ps` and wait for startup.
4. Open `http://localhost:14200` in Firefox. Set `FRONTEND_HOST_PORT` in `.env` to use another port; Auth email links use that port too.

For an existing setup, the new TLS volume is created independently of any older `.local-tls` folder. Existing application database volumes and `.env` encryption keys are retained. Certificates in the TLS volume must keep the same `LOCAL_TLS_PASSWORD`; an incomplete volume or incorrect password stops startup rather than overwriting certificates.

`docker compose down` stops the stack while retaining its named database and TLS volumes. Do not use `--volumes` if you need the accounts or appointments. The stack keeps one database per service and uses local HTTPS and authenticated gRPC between services. RabbitMQ is internal to Compose and uses authenticated AMQP over TLS; Appointment and Notification verify its certificate and hostname. The local certificate helper adds the RabbitMQ certificate to an existing TLS volume without replacing the other certificates. See `docs/decisions/appointment-container-integration.md`.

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
