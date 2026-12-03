# Local application containers

The root `compose.yaml` starts Auth, Profile, Scheduling, Insurance, Appointment, Gateway, Angular frontend and one PostgreSQL database per business service. RabbitMQ accepts authenticated AMQP over TLS on the local Docker network. Appointment and Notification verify the broker certificate and hostname; client authentication uses the configured RabbitMQ credentials. Notification and RabbitMQ handle appointment request, confirmation, decline, cancellation and completion events; appointment emails use Gmail SMTP; the Gateway exposes authenticated notification reads and mark-read operations. The existing Compose project name and database volumes are retained when upgrading from the earlier Appointment integration stack.

Follow the root README for setup and build commands. The frontend is at `http://localhost:14200`; the Gateway is at `http://localhost:18080`. Set `FRONTEND_HOST_PORT` in `.env` if needed. Swagger is exposed on the four localhost-only HTTPS service ports listed in the README.

Internal HTTPS verifies service DNS names. Scheduling gRPC verifies its server certificate and uses a dedicated secret; SOAP and internal Profile calls also require service secrets. The `tls-data` Docker volume contains development-only certificates and is initialized by the TLS setup container. Keep the volume and `.env` private. Do not change encryption keys or database passwords without a data migration plan.

`docker compose down` retains the data volumes. Service startup can take time; check `docker compose ps` and use `docker compose logs <service>` if requests initially fail. The optional `integration-tests` Compose profile creates separate disposable databases and is not necessary for running the application.

The synthetic booking script in `backend/appointment-service/scripts` is designed for an isolated test project, not the running application database. Browser journeys and Gmail delivery still require manual verification.

The TLS initialization container creates certificates on first startup and validates existing files on later runs. Existing host `.local-tls` directories are not modified. Set `RABBITMQ_PASSWORD`, `PROFILE_NOTIFICATION_SECRET` and `AUTH_NOTIFICATION_SECRET` in `.env` before starting the stack. Never change existing database or encryption keys when keeping data.
