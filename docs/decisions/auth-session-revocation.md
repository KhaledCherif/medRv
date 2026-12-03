# Auth session revocation

Each JWT has a unique token ID and a matching Auth-owned session row containing the account ID and expiry, but not the token. Auth validates signature, issuer, expiry, account and session status. Logout revokes only the presented session; other sessions remain active. `/auth/me` returns the current account and provides a revocation-aware authenticated read. Auth's MFA settings use the same check. Expired sessions are removed on later token issuance; already-running requests are not interrupted by logout.

The Gateway checks active session status through Auth `/api/v1/auth/me` for protected requests and fails closed when Auth is unavailable. Verifying a JWT signature alone cannot enforce revocation. Other services must not read Auth's database. Tokens issued before session tracking have no session row and are rejected.
