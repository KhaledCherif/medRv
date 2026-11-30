# Contracts

Reviewed interface artifacts belong here:

- `rest/` — OpenAPI specifications used by browser-to-Gateway REST APIs.
- `grpc/` — Protocol Buffer definitions for internal service calls.
- `events/` — Versioned event schemas.
- `soap/` — WSDL/XSD contracts for the Insurance Service and mock insurer.

Contract changes must be reviewed before implementation changes that depend on them. The approved baseline artifacts will be migrated in a dedicated contract change.
