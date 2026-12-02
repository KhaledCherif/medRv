CREATE TABLE doctor_decisions (
    appointment_id UUID PRIMARY KEY REFERENCES appointments(appointment_id),
    doctor_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    action VARCHAR(8) NOT NULL CHECK (action IN ('CONFIRM', 'DECLINE')),
    reason VARCHAR(500),
    state VARCHAR(16) NOT NULL CHECK (state IN ('PREPARED', 'COMPLETED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (doctor_id, idempotency_key)
);
