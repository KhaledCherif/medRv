# Auth Service

This is the initial Java 17 / Spring Boot foundation for Auth. It currently exposes only the Spring Boot health endpoint (`GET /actuator/health`); authentication endpoints and persistence are not implemented yet.

Run `mvn test` or `mvn spring-boot:run` from this directory. The default port is 8081 and can be changed with `AUTH_PORT`.

Gmail SMTP with an app password is the selected email provider. Auth will send its own verification and magic-link emails; the Notification Service remains responsible for appointment notifications. Email delivery and credential configuration are not implemented yet. Never commit real credentials.
