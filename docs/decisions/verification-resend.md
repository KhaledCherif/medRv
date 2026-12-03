# Verification resend

The Auth REST contract provides a resend request for an email address. Unknown, already verified, and cooldown-limited accounts receive the same accepted message as eligible accounts. Auth sends at most one verification email per account per minute, including the original registration email; previous unexpired verification links remain valid and individually single-use. A database row lock serializes requests for the same account. A failed mail delivery rolls back the new token. Auth and Gateway still need broader IP-based abuse protection; timing and delivery errors can expose account state.

The Angular verification screen accepts an email and explains the generic result. It also works without an existing verification token, so it is linked from registration. In synthetic mode no real email is sent.
