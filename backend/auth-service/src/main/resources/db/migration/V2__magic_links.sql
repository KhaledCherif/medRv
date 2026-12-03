CREATE TABLE magic_link_tokens (
    token_id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth_users(user_id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
