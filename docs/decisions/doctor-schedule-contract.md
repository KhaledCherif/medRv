# Doctor schedule management contract

The doctor-facing screen reads `GET /api/v1/schedules/me` through Gateway. Scheduling derives ownership from the authenticated session and returns the doctor's schedules with FREE, PENDING and BOOKED slots. Public availability continues to use its existing FREE-only slot response.

Doctors can create schedules with explicit intervals. A schedule can be updated or deleted only according to the backend's conflict checks; the frontend disables those controls when any listed slot is PENDING or BOOKED, but the backend must enforce ownership and prevent conflicting changes regardless of frontend state. A 409 on create or update represents a conflict. Schedule updates replace the submitted intervals, so the editor must show the full schedule and preserve its timezone.

Creation has no idempotency key in the current contract. After an ambiguous failure, clients must reload and inspect the schedule list before attempting another create; do not automatically retry. Interval dates are ISO instants; the screen identifies the time zone used for local entry and display. No recurring-rule contract or per-slot delete/update endpoint is defined. The API and backend are not yet implemented.
