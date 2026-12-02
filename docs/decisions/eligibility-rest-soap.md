# Booking eligibility: REST and SOAP

Decision: Angular sends patient eligibility requests as REST to Appointment Service through API Gateway. Appointment Service calls Insurance Service's existing SOAP `CheckEligibility` operation. Insurance Service owns the check and itself simulates the legacy insurer; there is no downstream insurer service. This adds no service and does not expose a REST API on Insurance Service.

The Appointment REST operation is defined in `contracts/rest/appointment.openapi.yaml`; the Insurance SOAP request and response remain in `contracts/soap/insurance/`. Appointment must derive the patient identity from the authenticated session, authorize the patient, validate the doctor/slot/service context, and pass trusted caller identity to Insurance. Member details must not be logged. A successful response represents a persisted check and includes its ID; an HTTP failure without a check is not an insurance outcome.

For the local implementation, the separate Appointment-to-Insurance shared secret authenticates Appointment; caller metadata carries the patient ID with role `PATIENT`. Insurance requires that ID to match the request patient and only returns a check to a matching caller. Appointment must authenticate the patient before asserting this identity. This plaintext shared-secret arrangement is loopback-only; encrypted cross-host transport remains to be designed. Checks expire 15 minutes after creation for all outcomes; the returned expiry is a deadline, not a promise that a slot remains free. Booking must reject expired or mismatched checks. Each request creates a new check; do not automatically retry an ambiguous request. Only check context and outcome are stored, not supplied member numbers or names.

The current SOAP retrieval response exposes patient, doctor, slot and expiry, but not the persisted service code or date. Before implementing booking, agree how Appointment validates the full service context against the saved check; the current response alone cannot establish that comparison.

For a `NOT_COVERED` or `SERVICE_UNAVAILABLE` result, the patient must explicitly choose to continue; a stopped flow creates no appointment. Any subsequent booking must verify that the check belongs to the patient and matches the booking context. Insurance eligibility is not a reimbursement guarantee.

Implementation still needs an agreed service-code catalogue, check expiry policy, secure service-to-service identity, and running backend services. The current frontend uses synthetic results only.
