# Backend services

This directory will contain the API Gateway and the independently buildable Spring Boot services. Each service will own its source, tests, migrations, and configuration.

`auth-service/` contains the initial Auth application foundation; authentication endpoints are not implemented yet. See its README for the current status.

Do not add a shared business-data module or direct cross-service database access.
