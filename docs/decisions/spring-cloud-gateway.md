# Spring Cloud Gateway

The API Gateway uses Spring Cloud Gateway Server MVC with the 2023.0.6 release train and Spring Boot 3.3.13. Routes forward the existing REST paths to Auth, Profile, Scheduling, Appointment and Notification without changing the API contracts.

The access filter allows only the existing public Gateway operations and methods, applies the per-client rate limit, and checks protected sessions with Auth. Private service-to-service endpoints are not routed. The existing Authorization and Idempotency-Key headers continue to reach the relevant services.

The MVC client uses a three-second connection timeout and a 20-second read timeout. The 2023.0.x Spring Cloud release train has reached the end of its open-source support; upgrading Spring Boot and Spring Cloud together is a future maintenance task.
