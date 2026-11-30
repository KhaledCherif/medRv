# Frontend

The Angular 16 application is in `frontend/medirdv-angular/`. It uses Tailwind CSS and the supplied MediRDV logo with the approved navy-and-teal visual identity.

## Current public screens

Registration is available at `/register`. It submits only the reviewed Auth contract fields (`email` and `initialRole`) and uses synthetic success data until the API Gateway/Auth Service route is available.

Magic-link login is available at `/login`. It uses the generic Auth response by design and never indicates whether a particular e-mail address has an account.

The one-time link callback is `/auth/magic-link?token=...`. A returned access token is kept in Angular memory only and is lost on refresh; no refresh-token endpoint is present in the reviewed contract.

The patient dashboard is at `/patient`, linked after a patient signs in. It displays the next pending or confirmed appointment and recent requests, with signed-out, access-denied, loading, empty and error states. Dates use the device's local timezone. The appointment service uses synthetic data until the Gateway is available; switching its `useMockData` flag off sends the in-memory bearer token to the paginated Appointment REST endpoint. The backend must implement the updated `startAt` reservation snapshot contract before integration.

- `/` — landing page.
- `/doctors` — doctor discovery, based on the Profile REST contract.
- `/doctors/:doctorId` — public doctor profile and available-slot snapshot, based on the Profile and Scheduling REST contracts.

On a doctor profile, choose a starting date or navigate by week, refresh the snapshot, and select a future slot. Times use the device's local timezone. The selection is cleared when availability is reloaded and does not reserve a slot; booking and insurance are not implemented by this screen.

Until the Profile and Scheduling services are available through the API Gateway, the corresponding Angular services use clearly isolated synthetic data. Set their `useMockData` flags to `false` only when the reviewed Gateway routes are running.

Run the app from `medirdv-angular` with `npm start`; production-check it with `npm run build`.

Run the unit suite with `npm test -- --watch=false --single-run` using Firefox. In restricted execution environments, Firefox may need permission to connect to the local Karma server.
