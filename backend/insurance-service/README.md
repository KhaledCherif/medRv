# Insurance Service

## Code layout

Under `src/main/java/com/medirdv/insurance`, `InsuranceApplication` starts the service, `soap/` contains the SOAP endpoint, and `core/` contains eligibility, declaration and member-fingerprint logic. Tests use the same package structure. The SOAP contract is in `contracts/soap/insurance`. Run `mvn clean test` to verify the service.

This service simulates the insurer itself; there is no downstream mock. The SOAP operations in `contracts/soap/insurance` cover membership, eligibility and declarations. Profile authenticates patients and sends the patient ID and supplied member number; a shared secret authenticates Profile. Insurance does not expose a REST business API or access Profile's database.

Requires Java 17 and Maven. Configure a unique `INSURANCE_SHARED_SECRET` of at least 32 characters in an ignored local environment file and supply the same value to Profile. Optionally configure comma-separated `INSURANCE_ACTIVE_MEMBERS` and `INSURANCE_INACTIVE_MEMBERS`; the bundled defaults include active, inactive, covered, not-covered and unavailable examples listed in [projectDoc.md](../../projectDoc.md). Other values produce `NOT_FOUND`. Use synthetic data only. Set `INSURANCE_PORT` to change the default 8088.

Set `INSURANCE_DB_URL`, `INSURANCE_DB_USER`, and `INSURANCE_DB_PASSWORD` for an Insurance-owned PostgreSQL database. Flyway creates the eligibility table. Run `mvn test` and `mvn spring-boot:run` from this directory. The SOAP endpoint binds to loopback by default. Plaintext SOAP is restricted to loopback unless MEDIRDV_LOCAL_PLAINTEXT is enabled for the local Docker network. Distinct shared secrets authenticate callers. Never expose the default plaintext configuration to another host.

Configure Profile with the same secret, `PROFILE_INSURANCE_URL` if the port differs, and a separate base64-encoded 32-byte `PROFILE_INSURANCE_ENCRYPTION_KEY`. Generate secrets using a cryptographically secure random generator, keep them outside version control, and back up the encryption key. Verify the profile flow using synthetic values; unavailable or invalid membership must not save any fields.

The Profile test `InsuranceServiceLiveTest` can exercise the real SOAP listener: start Insurance with the synthetic defaults, set `PROFILE_TEST_INSURANCE_URL` to its loopback URL and `INSURANCE_SHARED_SECRET` to the same secret, then run `mvn test` in `backend/profile-service`. Without the URL, this optional test is skipped. The full browser and PostgreSQL journey must still be verified separately.

## Synthetic insurance test numbers

These values are simulated; they are not real insurance policies. Enter them exactly as shown when editing a patient profile. A saved number can belong to only one patient at a time. The owner can replace a saved number; the previous number then becomes available again.

| Insurance number | Membership check | Appointment eligibility | Simulated declaration |
|---|---|---|---|
| `DEMO-ACTIVE` | Active | Covered | Accepted |
| `DEMO-ACTIVE-02` | Active | Covered | Accepted |
| `DEMO-ACTIVE-03` | Active | Covered | Accepted |
| `DEMO-ACTIVE-04` | Active | Covered | Accepted |
| `DEMO-ACTIVE-05` | Active | Covered | Accepted |
| `DEMO-SECOND` | Active | Not covered | Rejected |
| `DEMO-NOCOVER-02` | Active | Not covered | Rejected |
| `DEMO-NOCOVER-03` | Active | Not covered | Rejected |
| `DEMO-UNAVAILABLE` | Active | Service unavailable | Retryable unavailable result |
| `DEMO-INACTIVE` | Inactive | Cannot be added to a profile | Not applicable |
| `DEMO-INACTIVE-02` | Inactive | Cannot be added to a profile | Not applicable |
| `DEMO-INACTIVE-03` | Inactive | Cannot be added to a profile | Not applicable |
| Any unlisted value | Not found | Cannot be added to a profile | Not applicable |

Membership is checked when saving insurance in Profile; eligibility is a separate check for a specific appointment. An active membership therefore does not guarantee coverage. For a not-covered or unavailable result, the patient can explicitly choose to continue; a patient can also book without insurance. These defaults can be overridden with the `INSURANCE_*_MEMBERS` settings.

## Local database and eligibility

For a disposable database run `docker compose --profile integration-tests up -d insurance-test-db`. Set `INSURANCE_DB_URL=jdbc:postgresql://127.0.0.1:55435/medirdv_insurance_integration`, `INSURANCE_DB_USER=medirdv_insurance_test`, and `INSURANCE_DB_PASSWORD` to `LOCAL_DB_PASSWORD` from `.env`. Configure the separate `INSURANCE_APPOINTMENT_SECRET` as well. Never run destructive tests against application data.

Synthetic coverage defaults: the covered `DEMO-ACTIVE` examples are `COVERED`, `DEMO-SECOND` and `DEMO-NOCOVER` examples are `NOT_COVERED`, and `DEMO-UNAVAILABLE` is `SERVICE_UNAVAILABLE`; other numbers are `NOT_COVERED`. Override these using `INSURANCE_COVERED_MEMBERS`, `INSURANCE_NOT_COVERED_MEMBERS` and `INSURANCE_UNAVAILABLE_MEMBERS`. The response is a persisted check with a 15-minute expiry and a patient decision required for non-covered/unavailable outcomes. It includes the service code and date for booking-context verification. It is not a guarantee of reimbursement. Appointment and Gateway implement the booking and declaration integration.

Declarations use the same local Appointment service secret and the updated SOAP contract. The saved eligibility check supplies the synthetic declaration outcome; the declaration request does not repeat member information. Covered examples simulate acceptance, not-covered examples simulate rejection, and `DEMO-UNAVAILABLE` simulates a retryable provider fault without a stored declaration. Submission is idempotent and status is limited to the patient or doctor from the linked eligibility check. Checks created before V4 do not contain the new outcome and cannot produce a declaration; create fresh synthetic checks for testing. Old declaration requests and fingerprints are incompatible with the updated v1 request. See `docs/decisions/insurance-declarations.md` for migration and key requirements.
