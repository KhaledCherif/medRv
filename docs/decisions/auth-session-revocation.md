# Auth session revocation

Each JWT has a unique token ID and a matching Auth-owned session row containing the account ID and expiry, but not the token. Auth validates signature, issuer, expiry, account and session status. Logout revokes only the presented session; other sessions remain active. `/auth/me` returns the current account and provides a revocation-aware authenticated read. Auth's MFA settings use the same check. Expired sessions are removed on later token issuance; already-running requests are not interrupted by logout.

The Gateway does not yet exist. Verifying a JWT signature by itself cannot enforce revocation; Gateway integration must check active session status through Auth (the existing `/api/v1/auth/me` is one possible contract) and fail closed on unavailability, or adopt another reviewed revocation-aware contract. Other services must not read Auth's database. Tokens issued before session tracking have no session row and are rejected.
