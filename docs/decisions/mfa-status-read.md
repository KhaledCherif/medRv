# MFA status read

An authenticated account can read its own MFA enabled state using Auth REST `GET /api/v1/auth/mfa/status`. The response contains only `enabled`; the TOTP secret remains restricted to the setup response. Setup, code verification, re-authentication, rate limiting, secret protection and status enforcement belong to Auth Service. MFA recovery and the exact re-authentication mechanism remain backend design work.
