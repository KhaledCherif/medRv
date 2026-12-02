CREATE TABLE schedule_doctor_locks (
    doctor_id UUID PRIMARY KEY
);
CREATE TABLE schedules (
    schedule_id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL,
    timezone VARCHAR(100) NOT NULL
);
CREATE INDEX schedules_doctor_idx ON schedules (doctor_id);
CREATE TABLE slots (
    slot_id UUID PRIMARY KEY,
    schedule_id UUID NOT NULL REFERENCES schedules(schedule_id),
    doctor_id UUID NOT NULL,
    start_at TIMESTAMP WITH TIME ZONE NOT NULL,
    end_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('FREE', 'PENDING', 'BOOKED')),
    CHECK (start_at < end_at)
);
CREATE INDEX slots_doctor_time_idx ON slots (doctor_id, start_at, end_at);
