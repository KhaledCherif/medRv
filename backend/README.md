# Backend services

This directory contains the API Gateway and independently buildable Spring Boot services. Each service owns its source, tests, migrations and configuration. Read the service README for its responsibilities and configuration. Java sources and resources are under `src/main`, tests are under `src/test`, and `target` contains generated build output.

`auth-service/` implements registration, email verification and resend, magic-link sign-in, optional TOTP MFA, current-user and logout. See its README for setup and integration limitations.

`api-gateway/` contains the initial Auth routing and session checks. See its README for setup and current limitations.

`profile-service/` implements patient and doctor profile management, a specialties catalog and public doctor discovery through Gateway. It verifies new insurance numbers through the local Insurance SOAP service; see its README for setup.

`scheduling-service/` implements doctor schedule management, public availability and an authenticated gRPC slot lifecycle. REST endpoints are routed through Gateway; the container integration uses TLS for gRPC. See its README.

`insurance-service/` implements SOAP membership verification, persisted eligibility checks and simulated declarations. See its README and the WSDL in `contracts/soap/insurance`.

`appointment-service/` implements eligibility, booking, participant-authorized appointment reads, doctor decisions, cancellation, completion and declaration status using Auth, Profile, Scheduling gRPC and Insurance SOAP. Its REST endpoints are routed through Gateway.

The REST services Auth, Profile, Scheduling and Appointment expose Springdoc Swagger UI at `/swagger-ui.html` and generated OpenAPI JSON at `/v3/api-docs`. The reviewed designs are in `contracts/rest`. Generated descriptions and schemas can differ from the reviewed contracts. Insurance is SOAP-only; its WSDL is its API description. The Gateway routes APIs and does not own a separate business API. The root README lists the local-only documentation ports.

Do not add a shared business-data module or direct cross-service database access.

`notification-service/` provides the initial authenticated notification list and mark-as-read API with its own database. Event processing, email delivery, Gateway routing and Compose integration are still pending; see its README.
