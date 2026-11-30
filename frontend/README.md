# Frontend

The Angular 16 application is in `frontend/medirdv-angular/`. It uses Tailwind CSS and the supplied MediRDV logo with the approved navy-and-teal visual identity.

## Current public screens

- `/` — landing page.
- `/doctors` — doctor discovery, based on the Profile REST contract.
- `/doctors/:doctorId` — public doctor profile and available-slot snapshot, based on the Profile and Scheduling REST contracts.

Until the Profile and Scheduling services are available through the API Gateway, the corresponding Angular services use clearly isolated synthetic data. Set their `useMockData` flags to `false` only when the reviewed Gateway routes are running.

Run the app from `medirdv-angular` with `npm start`; production-check it with `npm run build`.
