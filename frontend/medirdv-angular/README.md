# MedirdvAngular

This project was generated with [Angular CLI](https://github.com/angular/angular-cli) version 16.1.0.

## Development server

Run `ng serve` for a dev server. Navigate to `http://localhost:4200/`. The application will automatically reload if you change any of the source files.

## Code scaffolding

Run `ng generate component component-name` to generate a new component. You can also use `ng generate directive|pipe|service|class|guard|interface|enum|module`.

## Build

Run `ng build` to build the project. The build artifacts will be stored in the `dist/` directory.

## Running unit tests

Run `ng test` to execute the unit tests via [Karma](https://karma-runner.github.io).

## Authentication demo

For local Auth integration, start Auth on `127.0.0.1:18081` and the Gateway on `127.0.0.1:18080`, then run `npm run start:auth-integration`. Angular proxies Auth calls to the Gateway and displays a banner: profiles, appointments, notifications, and other services remain synthetic. The normal `npm start` continues to use synthetic Auth. Do not use this mixed mode as a production configuration. See `backend/api-gateway/README.md` and `backend/auth-service/README.md` for server setup.

To use real patient and doctor profiles and doctor search, start Profile and its separate database, configure the Gateway's Profile URL, and run `npm run start:profile-integration`. See `backend/profile-service/README.md` for complete local steps. Scheduling is unavailable on real doctor profiles; appointments and other features remain synthetic. Profile can verify insurance membership using the local Insurance SOAP service when configured.

To also use real schedules and public availability, start Scheduling and run `npm run start:scheduling-integration`; see `backend/scheduling-service/README.md`. The real slot display does not permit booking while Appointment Service is unavailable. Other appointment features remain synthetic.

For real eligibility and appointments, use `npm run start:appointment-integration` with the container stack in `docs/decisions/appointment-container-integration.md`. The service date comes from each slot's schedule time zone. Notifications remain synthetic. The container booking check passed with synthetic accounts; the full browser journey and real email remain to be verified.

The booking insurance step shows saved patient profile details and offers an eligibility check; the application supplies the consultation code and service date. Patients can choose to continue without insurance, even if the profile or insurer is unavailable. No insurance declaration is sent for an appointment booked without insurance. See `docs/decisions/optional-insurance-booking.md`.

New and replacement schedule slots must start in the future. The form checks the device time and Scheduling checks the server time; past schedules remain visible and can be deleted when otherwise permitted.

Doctors can generate a preview for one date using one or more work periods and 15, 20 or 30 minute consultations. Periods must divide evenly into the chosen duration; the frontend rejects invalid or ambiguous local times around clock changes. The API receives explicit UTC slots and does not retain the original work periods or duration. Existing schedules remain editable as explicit intervals. Doctor and public profile pages show a seven-day calendar; schedule controls continue to operate on the complete schedule.

Signed-in doctors can open **Mes disponibilités** from the main navigation or from **Accès rapides** in the doctor dashboard. On smaller screens, the main navigation is inside the **Menu** button.

Auth uses synthetic responses by default (`AuthService.useMockData`). Login accepts a synthetic email except `unknown@example.test`, which demonstrates the account-not-found state. Open `/auth/verify-email?token=demo-verification` to demonstrate successful email verification; other nonempty tokens demonstrate the invalid-link state. These fixtures do not send email, create accounts, enforce token expiry or single use, or verify an actual account. The real verification flow posts the token to `/api/v1/auth/verify-email` through the Gateway. The verification email must link to this frontend route with the token query parameter.

The verification page offers a resend form, also linked from registration. Real mode posts the email to `/api/v1/auth/verify-email/resend`; synthetic mode displays a generic success and sends no email. Auth applies a one-minute per-account cooldown and does not disclose account status in its accepted response. Actual delivery and token validity are determined by Auth Service.

## MFA challenge demo

Open `/auth/magic-link?token=demo-mfa` and enter the synthetic code `123456`. An incorrect six-digit code demonstrates the error state. The challenge exists only in component memory and is lost on reload; request a new magic link if it expires or the page is reloaded. The synthetic fixture does not implement TOTP, token single use, rate limiting or real account security. In real mode `AuthService` posts the challenge token and code to `/api/v1/auth/mfa/verify`; Auth enforces expiry, single use and five-attempt locking.

## MFA account settings

After synthetic patient or doctor sign-in, visit `/account/security` or select **Sécurité du compte** on the dashboard. The demo accepts `123456` to enable or disable MFA and changes the next synthetic sign-in while the Angular app remains open; the QR code and secret are synthetic and are not a real TOTP enrollment. Reload resets the demo state. The QR is generated locally, and setup details are kept in memory and cleared after setup or leaving the screen. Real mode uses the Auth MFA status, setup, enable and disable endpoints. Auth implements encrypted TOTP setup and verification; real Gateway and service integration remains untested. An administrator-assisted recovery direction was agreed, but the reset workflow is not implemented.

## Patient profile demo

After sign-in, a missing patient profile prompts setup at `/patient/profile`. In synthetic mode profiles live only in Angular memory; use `DEMO-ACTIVE`, `DEMO-INACTIVE`, `DEMO-UNKNOWN`, or `DEMO-UNAVAILABLE` to demonstrate insurance outcomes. In profile-integration mode, Profile stores patient data through Gateway and verifies a submitted insurance number through the configured local Insurance SOAP service. Insurance uses `DEMO-ACTIVE`, `DEMO-INACTIVE`, and any unknown number such as `DEMO-MISSING`; an unavailable service returns an error and saves none of the request. The saved number is visible and editable in the patient's own profile. Booking eligibility remains a separate workflow under the Appointment contract.

## Doctor dashboard demo

Open `/auth/magic-link?token=demo-doctor` in synthetic mode, complete the doctor profile, then choose the doctor workspace to view `/doctor`. The editor is also available at `/doctor/profile`. Synthetic profiles live in Angular memory and do not update the separate public directory fixtures. Synthetic appointments are separate from patient demo data and reset on reload. `DoctorDashboardService.useMockData` controls dashboard and request data; with it disabled, the dashboard fetches all pages of authenticated `GET /api/v1/appointments/me` through the Gateway. `DoctorEditorService.useMockData` independently controls profile and specialty data; real mode uses the reviewed Profile endpoints. Real role authorization and ownership must be enforced by the backend.

## Doctor appointment requests

From the doctor dashboard, select **Demandes en attente** or visit `/doctor/requests`. Confirm a pending request or decline it with an optional reason (up to 500 characters). The dashboard and this screen share the same synthetic appointments in memory. Synthetic decisions do not change the separate patient or schedule fixtures and reset on reload.

Real mode posts to the reviewed confirm/decline REST endpoints with a bearer token and idempotency key. If the result is uncertain, retrying the same decision in the running app reuses its key and payload. The attempt is held only in memory, including across navigation; a full reload loses it. After reloading, inspect the refreshed appointment status before taking further action. Backend implementations must enforce transitions and authorization, honor idempotency, and coordinate slot status. Real integration is not yet implemented.

## Doctor appointment detail

Open an appointment from the doctor dashboard, request list or `/doctor/appointments`, which lists upcoming and past appointments. The detail screen shows the appointment status, local date and time, request time and patient display name. The name is synthetic in demo mode. In real mode Appointment must authorize the participant and call Profile's service-only name lookup; the backend must enforce this boundary. Pending appointments link to request decisions. Doctors can cancel confirmed appointments using a confirmation step. Uncertain cancellations can be retried using the same idempotency key while the app remains open; after reload inspect status before acting again. The synthetic cancellation does not update patient or scheduling fixtures.

## Notifications and navigation

The signed-in header includes a notification bell, role-specific navigation, and a **Mon compte** dropdown linking to the patient or doctor profile editor and two-factor authentication settings. On small screens it is inside **Menu**. A patient profile reports when an insurance number already belongs to another account and leaves the attempted changes unsaved. `/notifications` lists paginated notification fixtures and marks them read; `NotificationService.useMockData` controls demo mode. Fixtures are per account in browser memory, reset on reload, and are not produced by appointment events. Real mode uses Notification REST through Gateway; the Notification Service, event processing and authorization must still be implemented. Logout calls Auth's logout endpoint and clears the local session; if server revocation cannot be confirmed, the UI says so.

## Completing an appointment

The doctor dashboard lists past confirmed appointments. Open one and choose **Marquer comme terminé**, then confirm. The synthetic demo includes a past confirmed appointment; completion updates the shared doctor fixtures but does not submit a declaration or update patient and scheduling fixtures. Real mode posts to the reviewed completion endpoint through the Gateway with an idempotency key. Only the assigned doctor may complete a confirmed appointment at or after its start; the backend must enforce this using server time. The frontend uses the device clock for its convenience check, which can differ from server time.

An uncertain completion may be retried with the same key while the app remains open, including after navigation. A full reload loses the in-memory attempt; refresh and inspect the appointment status before acting again. A completed response means the declaration workflow was requested, not accepted. Backend completion, SOAP declaration processing and recovery are not implemented or verified by this demo.

## Declaration status

On a completed appointment, both the patient and doctor detail screens show a read-only declaration status. Synthetic mode displays a labeled `PENDING` fixture and does not create a declaration. Appointment integration mode uses the real declaration endpoint. The patient demo contains a completed appointment; the doctor demo can complete its past appointment to see the view. Fixtures for patients and doctors are separate.

Real mode reads `/api/v1/appointments/{appointmentId}/declaration` through the Gateway. Appointment Service must verify that the caller is the patient or assigned doctor, retain the declaration ID, and retrieve the status through Insurance SOAP. The UI distinguishes a missing declaration from a retrieval error and does not promise reimbursement. Backend status lookup and integration are not implemented.

## Doctor schedule demo

From the doctor dashboard choose **Mes disponibilités**, or visit `/doctor/schedule` after synthetic doctor sign-in. The screen starts with synthetic free, pending and booked slots, supports creating explicit intervals, and permits editing or deleting a schedule only when all its slots are free. Synthetic schedules are isolated in Angular memory; they do not update patient availability or appointment fixtures. Reload resets demo data. `DoctorScheduleService.useMockData` controls this feature; real mode uses the reviewed Scheduling REST endpoints through Gateway, which still require backend implementation and authorization.

Dates are entered and displayed in the device timezone and sent as ISO instants. The schedule's original timezone is preserved during edits. Ambiguous and nonexistent local times at clock changes are rejected. If the server response to a change is uncertain, the UI asks the doctor to refresh and inspect schedules before continuing; creation has no idempotency-key contract and is not automatically retried. A non-sensitive review marker is retained in session storage for that browser tab when available; it falls back to memory when storage is unavailable. Recurring rules are not implemented.

## Running end-to-end tests

Run `ng e2e` to execute the end-to-end tests via a platform of your choice. To use this command, you need to first add a package that implements end-to-end testing capabilities.

## Further help

To get more help on the Angular CLI use `ng help` or go check out the [Angular CLI Overview and Command Reference](https://angular.io/cli) page.

The access token and session details are kept in browser session storage to survive reloads in the same tab; logout and expiry clear them. The access token expires after 15 minutes by default and there is no refresh token. Closing the tab normally clears session storage, but browser session restoration or duplicated tabs can retain or copy it. Scripts running on the origin can read it, so XSS protection matters. If storage is unavailable, the session remains in memory only. The server still validates expiry and revocation.
