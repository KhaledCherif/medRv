# MediRDV Angular frontend

The Angular application groups screens under `src/app/features` and Gateway clients under `src/app/core`. See `../README.md` for the folder structure and the repository root README for the full local stack.

## Run locally

Start the complete application with the root `compose.yaml` and `.env`; Docker builds and serves Angular at `http://localhost:14200`. For optional host-based frontend development, install Node.js, run `npm ci` once, then `npm start` to serve Angular at `http://localhost:4200`. The development server proxies `/api/v1` requests to the Gateway at `http://127.0.0.1:18080`.

Normal builds use the Auth, Profile, Scheduling and Appointment services through the Gateway. The historical integration configuration names are retained for compatibility and now all use the same real-service settings. The app does not fall back to demonstration data when a service fails. The unit test configuration still uses synthetic fixtures, isolated from normal builds.

The Notification Service stores appointment lifecycle notifications and sends appointment emails, but its Gateway routes are not implemented. The notification page reports that notifications are unavailable until Gateway integration and does not display fabricated entries. The insurer is an intentional simulated SOAP service using synthetic insurance numbers; it is not a real insurance provider.

Run `npx ng test --watch=false --browsers=FirefoxHeadless` for the frontend tests. Firefox must be installed and `FIREFOX_BIN` may be set to its executable.

Access tokens and session details are held in session storage to survive reloads in the same tab. Logout or expiry clears them; there is no refresh token. Browser session restoration or duplicated tabs may retain or copy session storage. Scripts on the same origin can read it.
