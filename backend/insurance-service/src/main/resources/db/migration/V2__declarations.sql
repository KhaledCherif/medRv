CREATE TABLE declarations (
    declaration_id UUID PRIMARY KEY,
    appointment_id VARCHAR(100) NOT NULL UNIQUE,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    payload_fingerprint VARCHAR(44) NOT NULL,
    patient_id VARCHAR(100) NOT NULL,
    doctor_id VARCHAR(100) NOT NULL,
    eligibility_check_id UUID NOT NULL REFERENCES eligibility_checks(check_id),
    status VARCHAR(24) NOT NULL CHECK (status IN ('ACCEPTED', 'REJECTED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
