CREATE TABLE totp_configurations (
    user_id UUID PRIMARY KEY REFERENCES auth_users(user_id),
    encrypted_secret VARCHAR(512) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    setup_expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE mfa_challenges (
    challenge_id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth_users(user_id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0
);
