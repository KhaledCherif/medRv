# Authentication email delivery

Auth sends its own verification and magic-link emails through Gmail SMTP using a configured Gmail address and Google app password. The Notification Service remains responsible for appointment notifications. This keeps the authentication flow independent of the later Notification Service implementation.

The sender address and app password must be provided through deployment configuration, never committed or logged. An email address and app password must be set up by the project owner; do not put them in the repository or chat. Registration uses Gmail SMTP; delivery failures roll back account creation. Automated tests mock email delivery. Magic-link delivery remains to be implemented.
