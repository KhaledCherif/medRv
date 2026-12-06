# mediRdv contracts

Contracts are the source of truth for wire formats. Review contract changes before implementing providers or consumers. REST APIs use `/api/v1`; gRPC package and messages use `medirdv.scheduling.v1`; appointment events carry `eventVersion: 1`. Every Insurance Service operationâ€”eligibility and declarationâ€”is SOAP. There is no Insurance OpenAPI or REST API.

## Catalog

| Boundary | Contract | Provider â†’ consumer |
|---|---|---|
| Identity and sessions | [auth.openapi.yaml](rest/auth.openapi.yaml) | Auth Service â†’ Gateway/Angular |
| Patient and doctor profile data | [profile.openapi.yaml](rest/profile.openapi.yaml) | Profile Service â†’ Gateway/Angular |
| Availability and schedule management | [scheduling.openapi.yaml](rest/scheduling.openapi.yaml) | Scheduling Service â†’ Gateway/Angular |
| Booking and appointment lifecycle | [appointment.openapi.yaml](rest/appointment.openapi.yaml) | Appointment Service â†’ Gateway/Angular |
| Eligibility and declaration operations | [Insurance Service SOAP WSDL](soap/insurance/insurance-service.wsdl) | Profile and Appointment Services to Insurance Service |
| Notification history/read state | [notification.openapi.yaml](rest/notification.openapi.yaml) | Notification Service â†’ Gateway/Angular |
| Atomic slot lifecycle | [scheduling.proto](grpc/scheduling/v1/scheduling.proto) | Scheduling Service â†’ Appointment Service (gRPC) |
| Appointment lifecycle messages | [Event schemas](events/) | Appointment Service â†’ Notification Service (RabbitMQ) |

## Shared REST behavior

- JSON bodies; UUID identifiers; timestamps are RFC 3339/ISO 8601 instants.
- Appointment responses require `startAt`, captured from the successful or idempotently repeated Scheduling `ReserveSlot` response. This is an appointment snapshot; Scheduling owns slot state. This contract change must be implemented by both services before integration.
- Protected REST operations use bearer JWT. Insurance SOAP operations require authenticated caller identity and role/ownership checks; the concrete SOAP security mechanism remains a security decision.
- Auth MFA settings can read the authenticated account's enabled state without exposing the TOTP secret. Setup returns secret material only for provisioning; enable and disable require verification according to the Auth contract.
- Common error body is `{ "code": "...", "message": "...", "traceId": "...", "details": [] }`. Services must not expose stack traces, provider payloads, or sensitive insurance data.
- Retryable state-changing operations require idempotency behavior. Appointment booking, appointment actions, SOAP declaration submission, and gRPC slot transitions document idempotency keys.
- Gateway routes patient REST requests to Appointment Service for booking eligibility. Appointment calls Insurance Service via SOAP; Insurance Service has no REST API.
- The patient or assigned doctor may read a declaration's status through Appointment REST. Appointment Service enforces ownership, retains the declaration ID needed for Insurance SOAP status lookup, and does not expose member data. A 404 does not imply acceptance or rejection; 503 means the status is unavailable.
- An appointment participant may read the patient's display name and optional phone through Appointment REST. Appointment checks ownership and retrieves only those fields from Profile using a service-authenticated internal endpoint, which must not be routed publicly. A dedicated shared secret authenticates the caller. For the local university demo, container calls may use HTTP on the internal Docker network.

## RabbitMQ event catalog

Exchange: `mediRdv.appointments` (topic). Routing keys: `appointment.requested`, `appointment.confirmed`, `appointment.declined`, `appointment.cancelled`, `appointment.completed`.

| Event | Schema |
|---|---|
| AppointmentRequested | [appointment-requested.v1.schema.json](events/appointment-requested.v1.schema.json) |
| AppointmentConfirmed | [appointment-confirmed.v1.schema.json](events/appointment-confirmed.v1.schema.json) |
| AppointmentDeclined | [appointment-declined.v1.schema.json](events/appointment-declined.v1.schema.json) |
| AppointmentCancelled | [appointment-cancelled.v1.schema.json](events/appointment-cancelled.v1.schema.json) |
| AppointmentCompleted | [appointment-completed.v1.schema.json](events/appointment-completed.v1.schema.json) |

Consumers must tolerate duplicates using `eventId`; payloads intentionally omit insurance and medical details. Delivery/acknowledgment, dead-letter handling, and transactional outbox strategy are implementation decisions that must preserve the documented event shape.

## Decisions still needed before implementation

These contracts expose the stable documented scope and identify policy gaps rather than fabricating them:

1. Auth: access/refresh token lifecycle, email verification expiration, account conflict response, and MFA challenge/session behavior.
2. Profiles: mandatory patient fields, approved handling of DOB/address, doctor approval/visibility, and exact insurance member data required by a real provider.
3. Scheduling: recurring rule representation, slot generation and duration, plus update/delete behavior around existing reservations.
4. Booking: eligibility-check expiry/validity and recovery/compensation behavior if slot reservation succeeds but appointment persistence or event publication fails.
5. Appointment: pending appointment expiration; exact declaration input and workflow failure behavior. Completion is limited to the assigned doctor for confirmed appointments at or after the scheduled start; the server enforces this rule.
6. Insurance: SOAP authentication, endpoint, synthetic service codes, retry/deadline policy, and declaration behavior.
7. Security: public versus optional authentication for doctor search and availability, SOAP caller authentication/authorization, service-to-service identity, and authorization claims/roles.
8. gRPC: authentication metadata and deadline policy; result enums are defined, but transport-level mapping from result values to gRPC status codes must be agreed.

## Validation

No application code is generated by these files. When choosing tooling, validate every OpenAPI document, JSON Schema, proto compilation, and WSDL/XSD import as part of CI before implementation merges.

Profile onboarding uses GET /api/v1/patients/me (404 means setup needed), PUT to create, and PATCH for partial updates. Supplied insurance numbers are checked via Insurance SOAP before saving; omitted fields are preserved. If verification is unavailable, the request saves nothing and the patient may retry or save other fields separately. Magic-link requests return ACCOUNT_NOT_FOUND for unknown emails and must be rate limited; this intentionally exposes account existence. The frontend handles these flows in synthetic mode; the backend remains to be implemented.

Doctor profile onboarding and editing use authenticated GET /api/v1/doctors/me (404 means setup needed) and PUT /api/v1/doctors/me. On update PUT preserves omitted optional fields; supplied fields replace them. See the [doctor profile contract decision](../docs/decisions/doctor-profile-contract-proposal.md). The backend must implement and authorize these operations.

Doctor schedule management uses authenticated GET /api/v1/schedules/me and the existing schedule create, update and delete operations. The own-schedule response includes FREE, PENDING and BOOKED managed slots; public availability remains FREE-only. See the [schedule contract decision](../docs/decisions/doctor-schedule-contract.md).
