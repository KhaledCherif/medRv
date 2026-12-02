# Backend services

This directory will contain the API Gateway and the independently buildable Spring Boot services. Each service will own its source, tests, migrations, and configuration.

`auth-service/` implements registration, email verification and resend, magic-link sign-in, optional TOTP MFA, current-user and logout. See its README for setup and integration limitations.

`api-gateway/` contains the initial Auth routing and session checks. See its README for setup and current limitations.

`profile-service/` implements authenticated patient and doctor profile reads and updates and a specialties catalog, with insurance verification and discovery pending; see its README.

Do not add a shared business-data module or direct cross-service database access.
