# Authentication email delivery

Auth sends its own verification and magic-link emails through Gmail SMTP using a configured Gmail address and Google app password. The Notification Service remains responsible for appointment notifications. This keeps the authentication flow independent of the later Notification Service implementation.

The sender address and app password must be provided through deployment configuration, never committed or logged. An email address and app password must be set up by the project owner; do not put them in the repository or chat. Registration and magic-link requests use Gmail SMTP; delivery failures roll back the associated database changes. Automated tests mock email delivery. A direct registration, verification and sign-in journey was verified with real Gmail and PostgreSQL 16 on 1 December 2026; this did not exercise the frontend or Gateway.
