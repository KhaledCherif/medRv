# Frontend

The Angular 16 application is in `frontend/medirdv-angular/`. It uses Tailwind CSS and the supplied MediRDV logo with the approved navy-and-teal visual identity.

## Current public screens

Registration is available at `/register`. It submits only the reviewed Auth contract fields (`email` and `initialRole`) and uses synthetic success data until the API Gateway/Auth Service route is available.

Magic-link login is available at `/login`. It uses the generic Auth response by design and never indicates whether a particular e-mail address has an account.

The one-time link callback is `/auth/magic-link?token=...`. The access token is kept in browser session storage so a refresh in the same tab retains the session until logout or token expiry; no refresh-token endpoint is present in the reviewed contract. See the Angular README for browser storage limitations.

The patient dashboard is at `/patient`, linked after a patient signs in. It displays the next pending or confirmed appointment and recent requests, with signed-out, access-denied, loading, empty and error states. Dates use the device's local timezone. The appointment service uses synthetic data until the Gateway is available; switching its `useMockData` flag off sends the in-memory bearer token to the paginated Appointment REST endpoint. The backend must implement the updated `startAt` reservation snapshot contract before integration.

The patient appointments list is at `/patient/appointments`. It uses the contract's status filter and pagination, with doctor names resolved through the public Profile endpoint when available. Upcoming/past server filters and ordering are not defined in the current contract.

The appointment detail page at `/patient/appointments/:appointmentId` uses the authenticated Appointment detail endpoint. It shows the current status, dates and public doctor profile where available. Cancellation requires confirmation and calls the contract endpoint with an idempotency key; the backend decides eligibility and enforces the 24-hour rule. Uncertain retries reuse the key in the current in-memory session; refresh loses it, so check the appointment status before a new request. Synthetic mode demonstrates cancellation of a confirmed appointment at least 24 hours away, retaining the result only in memory. Synthetic cancellation of pending requests is unavailable because that policy remains undecided.

- `/` — landing page.
- `/doctors` — doctor discovery, based on the Profile REST contract.
- `/doctors/:doctorId` — public doctor profile and available-slot snapshot, based on the Profile and Scheduling REST contracts.

On a doctor profile, choose a starting date or navigate by week, refresh the snapshot, and select a future slot. Times use the device's local timezone. The selection is cleared when availability is reloaded and does not reserve a slot; booking and insurance are not implemented by this screen.

UI-10 is available after selecting a slot. A patient session and the member fields required by the Insurance SOAP contract are needed. Angular calls the Appointment eligibility REST endpoint via Gateway; Appointment will call Insurance SOAP. The isolated synthetic mode currently returns `COVERED`; no real insurance check occurs. A request failure is distinct from a returned `SERVICE_UNAVAILABLE` result. The service code catalogue and real backend integration remain open.

UI-11 reviews the selection and sends the Appointment booking request with an idempotency key. A retry in the same in-memory session reuses the same request and key; a reload loses them, so an uncertain submission must be checked with the service before starting another request. Synthetic booking results are not persisted and do not appear in the separately mocked dashboard. Only a returned `PENDING_CONFIRMATION` result is presented as a submitted request.

Patient and doctor profiles and doctor discovery can use the local `profile-integration` configuration through Gateway; see `backend/profile-service/README.md`. The separate `scheduling-integration` mode also connects real schedules and availability; see `backend/scheduling-service/README.md`. Booking from real availability remains disabled until Appointment Service is connected.

Run the app from `medirdv-angular` with `npm start`; production-check it with `npm run build`.

Run the unit suite with `npm test -- --watch=false --single-run` using Firefox. In restricted execution environments, Firefox may need permission to connect to the local Karma server.
