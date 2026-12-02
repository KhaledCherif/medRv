# Backend services

This directory will contain the API Gateway and the independently buildable Spring Boot services. Each service will own its source, tests, migrations, and configuration.

`auth-service/` implements registration, email verification and resend, magic-link sign-in, optional TOTP MFA, current-user and logout. See its README for setup and integration limitations.

`api-gateway/` contains the initial Auth routing and session checks. See its README for setup and current limitations.

`profile-service/` implements patient and doctor profile management, a specialties catalog and public doctor discovery through Gateway. It verifies new insurance numbers through the local Insurance SOAP service; see its README for setup.

`scheduling-service/` implements doctor schedule management, public availability and a locally authenticated gRPC slot lifecycle. The REST endpoints are routed through Gateway; cross-host gRPC transport is pending. See its README.

`insurance-service/` implements local SOAP membership verification, persisted eligibility checks, and simulated declarations. Appointment implements the eligibility client; declaration integration is pending. See its README.

`appointment-service/` implements eligibility, booking, participant-authorized appointment reads, doctor decisions, cancellation, completion and declaration status using Auth, Profile, Scheduling gRPC and Insurance SOAP. Gateway integration is not implemented yet; see its README.

Do not add a shared business-data module or direct cross-service database access.
