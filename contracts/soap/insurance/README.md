# Mock insurer SOAP contract

The Insurance Service has a SOAP-only boundary. `insurance-service.wsdl` and `insurance-service-types.xsd` define operations called by Appointment Service. Angular calls Appointment REST through Gateway for booking eligibility. `mock-insurer.wsdl` and `mock-insurer-types.xsd` define the separate downstream mock insurer. These are project demonstration contracts, not real insurer/provider contracts. Do not add REST endpoints to Insurance Service.

- `insurance-service.wsdl` defines `CheckEligibility`, `GetEligibilityCheck`, `SubmitDeclaration`, and `GetDeclarationStatus`.
- `insurance-service-types.xsd` defines the Insurance Service operations and normalized outcomes/statuses.
- `mock-insurer.wsdl` defines downstream document/literal operations `CheckEligibility` and `SubmitDeclaration`.
- `mock-insurer-types.xsd` defines downstream provider request/response data.
- Local demo addresses are `http://localhost:8088/soap/insurance/v1` (Insurance Service) and `http://localhost:8089/mock-insurer` (mock insurer); deployment configuration must override them.
- Downstream eligibility outcomes are `COVERED` and `NOT_COVERED`; Insurance Service also returns normalized `SERVICE_UNAVAILABLE` on provider SOAP faults, timeouts, malformed responses, or unavailability.
- A mock provider implementation should be configurable to return covered, not covered, SOAP fault/technical failure, and delayed timeout outcomes. Declaration should simulate acceptance, rejection, and technical failure. These behaviors are not encoded as special provider-specific fields in the WSDL.
- `requestId` is for request correlation. Declaration deduplication is represented by `idempotencyKey` at the Insurance Service boundary; downstream provider support must be mapped when integrating a real insurer.
- SOAP payloads contain sensitive member data. Use synthetic values in tests and demos; never log request/response bodies. Authenticate callers and authorize patient ownership at the SOAP endpoint.

The current project documents do not identify a real insurer, authentication mechanism, service codes, declaration payload, provider endpoint, timeout/retry policy, or regulatory requirements. Those must be established before replacing the mock boundary.

