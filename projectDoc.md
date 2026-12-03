# mediRdv: project walkthrough

This guide describes the implemented local Docker application and a demonstration from account creation to appointment completion. For installation and Swagger links, see [README.md](README.md). Use synthetic people and insurance numbers for demonstrations.

## Architecture

```mermaid
flowchart LR
  Browser[Angular browser] -->|REST / HTTP on localhost| Gateway[API Gateway]
  Gateway -->|REST / HTTPS| Auth[Auth]
  Gateway -->|REST / HTTPS| Profile[Profile]
  Gateway -->|REST / HTTPS| Scheduling[Scheduling]
  Gateway -->|REST / HTTPS| Appointment[Appointment]
  Gateway -->|REST / HTTPS| Notification[Notification]
  Profile -->|SOAP / HTTPS| Insurance[Insurance simulation]
  Appointment -->|SOAP / HTTPS| Insurance
  Appointment -->|gRPC / TLS| Scheduling
  Appointment -->|AMQP / TLS| RabbitMQ[RabbitMQ]
  RabbitMQ -->|AMQP / TLS| Notification
  Notification -->|private REST / HTTPS| Auth
  Notification -->|private REST / HTTPS| Profile
  Auth -->|SMTP / STARTTLS| Gmail[Gmail SMTP]
  Notification -->|SMTP / STARTTLS| Gmail
```

Each of the six business services owns its own PostgreSQL database; the Gateway has no business database. Services exchange IDs and use their APIs, rather than reading another service's tables. Docker Compose starts the frontend, Gateway, services, databases, RabbitMQ and a one-time certificate initializer. The browser uses REST via the Gateway; it does not call SOAP, gRPC or RabbitMQ directly.

- **Auth** owns accounts, email verification, magic-link login, sessions and optional authenticator-app MFA. Auth sends its own verification and login emails through Gmail SMTP. An access token is kept in browser session storage across refresh, until its expiry, logout or tab/window session ends; there is no refresh token.
- **Profile** owns patient and doctor profiles and the specialties catalog. Doctor profile IDs differ from Auth account IDs. Profile verifies a supplied insurance number with Insurance over SOAP before saving it; a number can belong to only one patient. Partial updates preserve omitted data.
- **Scheduling** owns working periods and slots. The doctor chooses a date, start and end time, and consultation duration; the UI generates slots. Scheduling stores them and controls FREE, PENDING and BOOKED states. It resolves the doctor's profile through Profile.
- **Appointment** owns the appointment lifecycle and coordinates booking, insurance eligibility and declarations. It calls Scheduling over authenticated TLS gRPC for slot operations and Insurance over SOAP. Appointment changes are persisted with an event in an outbox so a temporary RabbitMQ failure does not undo the appointment.
- **Insurance** is the simulated legacy insurer itself, exposing SOAP to Profile and Appointment. It checks membership and appointment-specific eligibility, and simulates declarations. The results are test outcomes, not real insurer decisions or reimbursement guarantees.
- **Notification** consumes appointment events from RabbitMQ, records an in-app notification per recipient, and sends an email through Gmail. It resolves the doctor's account ID from Profile and verified recipient email from Auth through private service-authenticated endpoints. The email worker retries up to five times; a failed email does not cancel an appointment. The event consumer deduplicates by event ID; repeated failures go to a dead-letter queue for manual investigation.
- **Gateway** is the entry point for the browser. It routes the reviewed REST operations, checks active sessions with Auth on protected routes, and applies rate limits. The services still enforce their own permissions. The Gateway does not expose the private service-to-service lookups.

The local stack uses HTTPS between the Gateway and services, HTTPS for internal SOAP and private REST, TLS for Scheduling gRPC, and TLS for AMQP between RabbitMQ and its service clients. Local certificates are self-signed; the browser displays a warning on service Swagger pages. The local frontend and Gateway ports use HTTP on localhost; database and RabbitMQ administrative connections are not covered by the AMQP TLS claim. This is a local demonstration configuration, not a production security design.

## Synthetic insurance numbers

These are defaults for the bundled simulated insurer and can be overridden in Insurance configuration. Match case exactly. A number can be saved by only one patient at a time.

| Number | Membership | Eligibility | Simulated declaration |
|---|---|---|---|
| `DEMO-ACTIVE`, `DEMO-ACTIVE-02`, `DEMO-ACTIVE-03`, `DEMO-ACTIVE-04`, `DEMO-ACTIVE-05` | Active | Covered | Accepted |
| `DEMO-SECOND`, `DEMO-NOCOVER-02`, `DEMO-NOCOVER-03` | Active | Not covered | Rejected if a declaration is submitted |
| `DEMO-UNAVAILABLE` | Active | Service unavailable | Retryable unavailable result |
| `DEMO-INACTIVE`, `DEMO-INACTIVE-02`, `DEMO-INACTIVE-03` | Inactive | Cannot be saved as a new profile number | Not applicable |
| Any unlisted number | Not found | Cannot be saved as a new profile number | Not applicable |

Membership is checked when adding insurance; eligibility is a separate check for the selected appointment. An eligibility check expires after 15 minutes. The patient may continue without insurance, or explicitly proceed after a not-covered or unavailable result.

## Demonstration: an insured appointment from start to finish

**Preparation:** start Docker Compose and open the frontend as described in the README. Use a doctor account and a different patient account with email inboxes you can access. The local sender needs a valid Gmail app password. If the databases have been reset, register both accounts again. Do not share verification links, magic links, MFA codes or secrets.

1. **Register and sign in.** Create a doctor and a patient account, verify each email and sign in using the magic link. Complete each profile when prompted. Optional: activate MFA under account security using an authenticator app.
   - Angular calls the Gateway, which forwards to Auth. Auth stores the account and verification/session data and sends the emails. If MFA is enabled, the magic link leads to an MFA challenge before an access token is issued. Profile stores the completed patient or doctor profile in its own database.
2. **Add patient insurance.** In the patient profile, add `DEMO-ACTIVE` and save. Verify it is shown after reloading the profile. Optionally try an inactive number or an unlisted number; the change should be rejected and previous saved data preserved. A number already used by a different patient is rejected.
   - Gateway forwards the profile update to Profile. Profile calls Insurance `CheckMembership` over authenticated SOAP. Only an active result permits the number to be saved; Profile encrypts the number. The inactive and not-found responses are distinct from an unavailable service.
3. **Create availability.** As the doctor, open Mes disponibilites, choose a future date, for example 09:00 to 10:00 with 30-minute consultations, preview the two slots and save.
   - The browser generates the two intervals and sends them via Gateway to Scheduling. Scheduling gets the signed-in doctor's profile ID from Profile, validates ownership and times, then stores the schedule and FREE slots.
4. **Find the doctor and choose a slot.** As the patient, search by name or specialty, open the profile, pick one of the future available slots and choose to check insurance coverage. The UI supplies the consultation service code and service date.
   - Gateway queries Profile for doctor information and Scheduling for public FREE slots. Appointment requests eligibility from Insurance via SOAP. Insurance returns a saved COVERED check; the frontend shows the result. A public slot is a snapshot, not a reservation.
5. **Request the appointment.** Review and submit the request. It should appear as awaiting the doctor's decision. Check notifications and email for both accounts.
   - Appointment checks the eligibility context and expiry, then asks Scheduling over gRPC to reserve the specific slot. Scheduling atomically changes it from FREE to PENDING. Appointment records the pending appointment and an outbox event. The outbox publisher sends the event to RabbitMQ; Notification consumes it, resolves recipients, stores their notifications and sends email asynchronously. The booking is not rolled back if email fails.
6. **Confirm.** Sign in as the doctor, open the request and confirm it. Both accounts should see the updated status and receive another notification and email. Mark a notification read and refresh to verify the state persists.
   - Appointment verifies that the doctor is assigned to the appointment and asks Scheduling to change the slot from PENDING to BOOKED. Appointment records CONFIRMED and publishes the corresponding event through the outbox and RabbitMQ. Notification processes it as before; Gateway forwards list and mark-read calls to Notification.
7. **Complete and inspect declaration.** At or after the scheduled start, the assigned doctor marks the appointment completed. Open the insurance declaration section on the appointment and refresh its status. `DEMO-ACTIVE` produces a simulated accepted declaration; a launched request alone is not confirmation of acceptance.
   - Appointment enforces the start-time rule and records COMPLETED with a declaration task. Its worker submits the saved eligibility reference to Insurance over SOAP. Insurance persists a simulated declaration; Appointment retrieves its status for an authorized participant. Completion also publishes an asynchronous notification event.

To demonstrate other outcomes, use a different unused active number: `DEMO-SECOND` for not-covered or `DEMO-UNAVAILABLE` for unavailable, then explicitly choose whether to proceed. With no saved insurance, choose Continuer sans assurance; no insurance declaration is submitted for that appointment. The patient may cancel at least 24 hours before the start; the doctor may cancel without that time restriction. Decline and cancellation release the slot through Scheduling.

## Data reset and troubleshooting

A database reset removes accounts, MFA enrollment, profiles, schedules, bookings, insurance checks, declarations and stored notifications. Clearing RabbitMQ data removes queued and dead-letter events. Flyway recreates schemas and the specialties catalog when the stack starts. Existing browser sessions will no longer be valid; sign in using newly registered accounts. TLS certificates and `.env` secrets are separate from the business data and should be retained.

Check `docker compose ps` and `docker compose logs --tail=50 <service>` when a service is unavailable. List queue counts with `docker compose exec rabbitmq rabbitmqctl list_queues name messages`. Email may be delayed by retries; verify the sender configuration and inbox. Automatic dead-letter replay and automatic retry after a final email failure are not implemented. RabbitMQ has a fixed Docker hostname so its node identity and data remain consistent across container recreation.
