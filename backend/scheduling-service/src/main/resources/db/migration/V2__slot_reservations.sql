ALTER TABLE slots ADD COLUMN appointment_id UUID;
ALTER TABLE slots ADD COLUMN patient_id UUID;
CREATE UNIQUE INDEX slots_appointment_unique ON slots (appointment_id);
CREATE TABLE slot_appointment_locks (
    appointment_id UUID PRIMARY KEY
);
CREATE TABLE slot_operation_locks (
    operation VARCHAR(16) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    PRIMARY KEY (operation, idempotency_key)
);
CREATE TABLE slot_operations (
    operation VARCHAR(16) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    result VARCHAR(32) NOT NULL,
    slot_id UUID NOT NULL,
    appointment_id UUID NOT NULL,
    current_status VARCHAR(16),
    start_at TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (operation, idempotency_key)
);
