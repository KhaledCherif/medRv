# Notification Service

Notification stores in-app notifications and implements the authenticated list and idempotent mark-as-read operations in `contracts/rest/notification.openapi.yaml`. It validates sessions through Auth, stores records in its own PostgreSQL database and exposes Swagger at `/swagger-ui.html`. Users can read only their own records.

The first event consumer handles `AppointmentRequested` from the durable RabbitMQ queue. It looks up the doctor account through Profile's private, authenticated endpoint and stores notifications for the patient and doctor. Processing and event-ID deduplication share one database transaction. Consumer failures are retried three times, then sent to `medirdv.notifications.dead`; inspect the queue and correct the cause before manually arranging replay. Inspect queue counts with `docker compose exec rabbitmq rabbitmqctl list_queues name messages`. Automatic replay and alerting are not implemented. Events contain identifiers, not medical or insurance data.

Set `NOTIFICATION_DB_URL`, `NOTIFICATION_DB_USER`, `NOTIFICATION_DB_PASSWORD`, `NOTIFICATION_AUTH_URL`, `NOTIFICATION_PROFILE_URL`, `PROFILE_NOTIFICATION_SECRET`, `RABBITMQ_HOST`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, and `NOTIFICATION_EVENTS_ENABLED=true` when running with RabbitMQ. Local Compose supplies them. The default port is 8085. Run `mvn test` or `mvn package` for the service checks.

Confirmation, decline, cancellation and completion events, email delivery, Gateway routing and the frontend connection are not implemented yet. The broker uses authenticated plaintext AMQP only inside the local Docker network; it is not a production transport configuration.
