# Insurance Service: membership increment

This service simulates the insurer itself; there is no downstream mock. The implemented SOAP operation is `CheckMembership` in `contracts/soap/insurance`. Eligibility checks and declaration operations remain future work. Profile authenticates patients and sends the patient ID and supplied member number; the shared secret authenticates Profile. Insurance does not expose a REST business API or access Profile's database.

Requires Java 17 and Maven. Configure a unique `INSURANCE_SHARED_SECRET` of at least 32 characters in an ignored local environment file and supply the same value to Profile. Optionally configure comma-separated `INSURANCE_ACTIVE_MEMBERS` and `INSURANCE_INACTIVE_MEMBERS`; defaults are the synthetic active examples `DEMO-ACTIVE` and `DEMO-SECOND`, and inactive example `DEMO-INACTIVE`. Other values produce `NOT_FOUND`. Use synthetic data only. Set `INSURANCE_PORT` to change the default 8088.

Run `mvn test` and `mvn spring-boot:run` from this directory. The SOAP endpoint binds to `127.0.0.1`, and the Profile client allows loopback HTTP only. The secret and patient data travel over unencrypted HTTP: this setup is strictly for local development. Cross-host/container use requires an agreed encrypted service-to-service transport and must not reuse this localhost setup.

Configure Profile with the same secret, `PROFILE_INSURANCE_URL` if the port differs, and a separate base64-encoded 32-byte `PROFILE_INSURANCE_ENCRYPTION_KEY`. Generate secrets using a cryptographically secure random generator, keep them outside version control, and back up the encryption key. Verify the profile flow using synthetic values; unavailable or invalid membership must not save any fields.

The Profile test `InsuranceServiceLiveTest` can exercise the real SOAP listener: start Insurance with the synthetic defaults, set `PROFILE_TEST_INSURANCE_URL` to its loopback URL and `INSURANCE_SHARED_SECRET` to the same secret, then run `mvn test` in `backend/profile-service`. Without the URL, this optional test is skipped. The full browser and PostgreSQL journey must still be verified separately.
