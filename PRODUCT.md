# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **Patients** in Tunisia, French-speaking, booking a consultation with a doctor. Many are older or not comfortable with technology: they need plain language, generous targets, and flows that forgive mistakes and explain what happens next.
- **Doctors** managing their own availability, deciding on incoming requests, and closing out consultations (completion and insurance declaration).
- **Evaluators** (university jury) who judge the product through the scripted demonstration in `projectDoc.md`. The product must hold up both as a graded demo and as a credible real service; neither audience is secondary.

## Product Purpose

MediRDV lets a patient find a doctor by name or specialty, pick a free slot, check insurance coverage for that specific appointment, and request it; the doctor confirms or declines, later marks it completed, and a (simulated) insurance declaration follows. Both sides are kept informed by in-app notifications and email. Success: a patient can go from search to a confirmed appointment without help, always knowing the state of their request, and the end-to-end demo runs cleanly in front of a jury.

## Positioning

Insurance is part of the booking, not an afterthought: eligibility is checked per appointment before the request is sent (CNAM-style national insurer, simulated over SOAP), the patient sees an honest covered / not covered / unavailable result, and may knowingly proceed or continue without insurance. After completion, the declaration status is visible on the appointment. A booking is a request the doctor decides on, not an instant reservation.

## Operating Context

- Patients: search → doctor profile → slot → eligibility check → review → request → follow status in "Mes rendez-vous" and notifications. Cancellation allowed up to 24 h before the start.
- Doctors: "Mes disponibilités" (date, start/end, consultation duration → generated slots), request review (confirm/decline), appointment list, completion at or after start time, declaration status.
- Accounts: registration with email verification, passwordless magic-link sign-in, optional authenticator-app MFA, profile completion on first sign-in.
- Demo is run locally via Docker Compose and shown in Firefox.

## Capabilities and Constraints

- Angular 16 + Tailwind CSS frontend behind a Spring Cloud Gateway; browser talks REST only.
- UI language is French; terminology follows the existing screens (Espace patient, Espace médecin, Mes rendez-vous, Mes disponibilités, Continuer sans assurance).
- Slot states: FREE, PENDING, BOOKED. Appointment states: pending request, confirmed, declined, cancelled, completed.
- Eligibility check expires after 15 minutes. A public slot is a snapshot, not a reservation.
- Insurance results and declarations are **simulated test outcomes**, never real insurer decisions or reimbursement guarantees; the UI must not imply otherwise.
- Email can be delayed by retries; a failed email never cancels an appointment.
- Session lives in browser session storage; no refresh token.

## Brand Commitments

- Name: **MediRDV**. Tagline: "Prenez soin de votre temps".
- Logo: `frontend/medirdv-angular/src/assets/brand/medirdv-logo.png`.

## Evidence on Hand

- Synthetic insurance numbers and full demo script in `projectDoc.md`.
- No real patients, doctors, testimonials, partner clinics, ratings, or usage statistics exist. Do not fabricate any; use clearly synthetic data only.

## Product Principles

1. **State is never ambiguous.** Every request, slot, and declaration shows where it stands and what happens next.
2. **Honest about insurance.** Show coverage results as they are, including unavailable; never promise reimbursement.
3. **Built for the least confident patient.** Plain French, one decision at a time, recoverable errors.
4. **Two sides, one appointment.** Patient and doctor views describe the same appointment in consistent terms.
5. **Demo-proof.** Every step of the walkthrough works and reads clearly on its own.

## Accessibility & Inclusion

- WCAG 2.1 AA is required.
- Design for older and less tech-savvy patients: readable text sizes, large touch targets, clear focus states, no reliance on color alone, explicit confirmation and error messages in plain French.
