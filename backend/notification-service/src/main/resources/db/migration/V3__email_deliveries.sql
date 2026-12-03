CREATE TABLE email_deliveries (
 notification_id UUID PRIMARY KEY REFERENCES notifications(notification_id),
 recipient_id UUID NOT NULL,
 state VARCHAR(16) NOT NULL,
 attempts INTEGER NOT NULL DEFAULT 0,
 next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
 last_attempt_at TIMESTAMP WITH TIME ZONE,
 sent_at TIMESTAMP WITH TIME ZONE
);
CREATE INDEX email_deliveries_pending_idx ON email_deliveries(state, next_attempt_at);
