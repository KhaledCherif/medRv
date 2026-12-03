CREATE TABLE appointment_cancellations (
    appointment_id UUID PRIMARY KEY REFERENCES appointments(appointment_id),
    actor_role VARCHAR(16) NOT NULL CHECK (actor_role IN ('PATIENT', 'DOCTOR')),
    actor_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    reason VARCHAR(500),
    state VARCHAR(16) NOT NULL CHECK (state IN ('PREPARED', 'COMPLETED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (actor_role, actor_id, idempotency_key)
);
