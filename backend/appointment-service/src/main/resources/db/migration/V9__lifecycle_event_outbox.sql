CREATE TABLE appointment_event_outbox_v2 (
    event_id UUID PRIMARY KEY,
    appointment_id UUID NOT NULL,
    patient_id UUID NOT NULL,
    doctor_id UUID NOT NULL,
    slot_id UUID NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    event_type VARCHAR(32) NOT NULL,
    appointment_status VARCHAR(32) NOT NULL,
    cancelled_by VARCHAR(16),
    UNIQUE (appointment_id, event_type)
);
INSERT INTO appointment_event_outbox_v2 (event_id, appointment_id, patient_id, doctor_id, slot_id, occurred_at, published_at, event_type, appointment_status)
 SELECT event_id, appointment_id, patient_id, doctor_id, slot_id, occurred_at, published_at, 'REQUESTED', 'PENDING_CONFIRMATION' FROM appointment_event_outbox;
DROP TABLE appointment_event_outbox;
ALTER TABLE appointment_event_outbox_v2 RENAME TO appointment_event_outbox;
CREATE INDEX appointment_event_outbox_pending_idx ON appointment_event_outbox(published_at, occurred_at);
