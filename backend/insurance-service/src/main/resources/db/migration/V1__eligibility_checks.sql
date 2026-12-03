CREATE TABLE eligibility_checks (
    check_id UUID PRIMARY KEY,
    patient_id VARCHAR(100) NOT NULL,
    doctor_id VARCHAR(100) NOT NULL,
    slot_id VARCHAR(100) NOT NULL,
    service_code VARCHAR(100) NOT NULL,
    service_date DATE NOT NULL,
    outcome VARCHAR(24) NOT NULL CHECK (outcome IN ('COVERED', 'NOT_COVERED', 'SERVICE_UNAVAILABLE')),
    checked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
