# Booking eligibility: REST and SOAP

Decision: Angular sends patient eligibility requests as REST to Appointment Service through API Gateway. Appointment Service calls Insurance Service's existing SOAP `CheckEligibility` operation. Insurance Service owns the check and itself simulates the legacy insurer; there is no downstream insurer service. This adds no service and does not expose a REST API on Insurance Service.

The Appointment REST operation is defined in `contracts/rest/appointment.openapi.yaml`; the Insurance SOAP request and response remain in `contracts/soap/insurance/`. Appointment must derive the patient identity from the authenticated session, authorize the patient, validate the doctor/slot/service context, and pass trusted caller identity to Insurance. Member details must not be logged. A successful response represents a persisted check and includes its ID; an HTTP failure without a check is not an insurance outcome.

For a `NOT_COVERED` or `SERVICE_UNAVAILABLE` result, the patient must explicitly choose to continue; a stopped flow creates no appointment. Any subsequent booking must verify that the check belongs to the patient and matches the booking context. Insurance eligibility is not a reimbursement guarantee.

Implementation still needs an agreed service-code catalogue, check expiry policy, secure service-to-service identity, and running backend services. The current frontend uses synthetic results only.
