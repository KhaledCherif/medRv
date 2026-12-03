# Notification Service

This first increment implements the authenticated notification list and idempotent mark-as-read endpoints from `contracts/rest/notification.openapi.yaml`. It validates sessions through Auth, stores records in its own PostgreSQL database and exposes Swagger at `/swagger-ui.html`. The owner alone can access a record. Configure `NOTIFICATION_DB_URL`, `NOTIFICATION_DB_USER`, `NOTIFICATION_DB_PASSWORD` and `NOTIFICATION_AUTH_URL`; the default port is 8085.

Appointment events, RabbitMQ, email delivery, Gateway routing, and the frontend connection are not implemented in this increment. Consequently this service does not yet create notifications. Run `mvn test` for the focused tests and `mvn package` to build it.
