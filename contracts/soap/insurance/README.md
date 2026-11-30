# Simulated Insurance Service SOAP contract

The Insurance Service itself simulates the legacy insurer. Profile Service and Appointment Service call this single SOAP service; no separate downstream mock insurer is part of the baseline. Angular uses REST through Gateway only.

- `insurance-service.wsdl` and `insurance-service-types.xsd` define `CheckMembership`, `CheckEligibility`, `GetEligibilityCheck`, `SubmitDeclaration`, and `GetDeclarationStatus`.
- Profile sends `CheckMembership` before saving a new insurance number. `ACTIVE` permits saving; `INACTIVE` or `NOT_FOUND` does not. A SOAP fault or timeout is not an invalid membership; Profile reports unavailable. The provisional policy is to save no changes and permit retry.
- Appointment checks coverage separately with the appointment context; active membership does not guarantee coverage. The Insurance Service owns booking checks and declarations.
- Use synthetic configurable members and outcomes for active, inactive, missing, covered, not covered, unavailable and declaration scenarios. `SERVICE_UNAVAILABLE` remains a possible recorded booking outcome; a failed SOAP call without a persisted check is an error, not a fabricated outcome.
- The demo address `http://localhost:8088/soap/insurance/v1` is illustrative and must be configurable. Authenticate service callers and enforce patient ownership; the SOAP authentication mechanism is still to be selected. Never log member numbers or SOAP bodies.
- This is a project-defined simulation, not a real insurer contract. Any real integration requires a separate reviewed design.
