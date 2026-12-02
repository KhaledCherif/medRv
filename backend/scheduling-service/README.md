# Scheduling Service

This independently buildable Spring Boot foundation exposes `GET /actuator/health`. It does not yet implement schedules, slots, persistence, authorization, REST or gRPC operations. Scheduling owns slot state; the reviewed contracts are in `contracts/rest/scheduling.openapi.yaml` and `contracts/grpc/scheduling/v1/scheduling.proto`.

Requires Java 17 and Maven. From this directory:

```sh
mvn test
mvn spring-boot:run
```

The default port is 8083; override it with `SCHEDULING_PORT`. No database is required for this foundation. Check `http://localhost:8083/actuator/health` when using the default port.
