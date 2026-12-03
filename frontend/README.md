# Frontend

The Angular 16 application is in `medirdv-angular/`. Its source is in `src/app`, environment configurations are in `src/environments`, and component tests are kept beside their code. It uses Tailwind CSS and the MediRDV visual identity.

Within `src/app`, `features/` groups screens by authentication, appointments, doctors, patients and notifications; reusable patient-name presentation is in `features/shared/`. `core/` groups API models and services by authentication, appointments, profiles, scheduling and notifications. Each component's template and tests remain alongside it. The root app module and routing module connect these features.

The `appointment-integration` configuration connects Auth, Profile, Scheduling and Appointment through the Gateway; notifications are unavailable until Gateway integration is implemented. See the root README for the unified local setup and `medirdv-angular/README.md` for frontend development commands.
