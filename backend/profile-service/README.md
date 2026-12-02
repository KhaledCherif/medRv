# Profile Service

This initial Spring Boot foundation starts independently and exposes `GET /actuator/health`. It does not yet implement patient or doctor profiles, authentication, persistence, Gateway routing, or Insurance SOAP integration. Those features will be implemented incrementally against the reviewed contracts.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

The default port is 8082; set `PROFILE_PORT` to override it. Check `http://localhost:8082/actuator/health` when using the default port. No database is required for this foundation.
