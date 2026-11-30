# Documentation

Project documentation is kept close to the implementation and organized as the project grows:

- `project/`: product scope, requirements, domain model, and backlog.
- `architecture/`: service boundaries, protocol decisions, and diagrams.
- `team-workflow/`: contribution, development, and UI/UX guidance.
- `decisions/`: concise architecture decision records (ADRs).

The approved planning documents and interface contracts supplied with the project are the current baseline. Copy or migrate them here only in a dedicated documentation/contract change so their history and review remain clear.

The booking eligibility protocol decision is recorded in [eligibility-rest-soap.md](decisions/eligibility-rest-soap.md).

The revised simulated insurer, profile onboarding, and sign-in behavior are described in [profile-insurance-simulation.md](decisions/profile-insurance-simulation.md). The frontend supports sign-in and patient profile setup in synthetic mode; the backend services remain to be implemented.

The [doctor profile contract decision](decisions/doctor-profile-contract-proposal.md) defines authenticated own-profile loading and safe updates for UI-17.

The [doctor schedule contract decision](decisions/doctor-schedule-contract.md) defines the own-schedule view and conflict handling for UI-18.
