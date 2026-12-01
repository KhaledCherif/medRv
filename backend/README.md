# Backend services

This directory will contain the API Gateway and the independently buildable Spring Boot services. Each service will own its source, tests, migrations, and configuration.

`auth-service/` implements registration, email verification and resend, magic-link sign-in and optional TOTP MFA; current-user and logout endpoints are not implemented yet. See its README for setup and current status.

Do not add a shared business-data module or direct cross-service database access.
