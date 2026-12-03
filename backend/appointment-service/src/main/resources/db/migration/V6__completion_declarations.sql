CREATE TABLE appointment_completions (
    appointment_id UUID PRIMARY KEY REFERENCES appointments(appointment_id),
    doctor_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    declaration_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (doctor_id, idempotency_key)
);
