CREATE TABLE booking_attempts (
    patient_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    appointment_id UUID NOT NULL UNIQUE,
    doctor_id UUID NOT NULL,
    slot_id UUID NOT NULL,
    eligibility_check_id UUID NOT NULL,
    proceed_despite_outcome BOOLEAN,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    state VARCHAR(16) NOT NULL CHECK (state IN ('PREPARED', 'COMPLETED', 'CONFLICT', 'EXPIRED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (patient_id, idempotency_key)
);
