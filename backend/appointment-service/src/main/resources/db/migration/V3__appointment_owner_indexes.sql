CREATE INDEX appointments_patient_start_idx ON appointments (patient_id, start_at);
CREATE INDEX appointments_doctor_start_idx ON appointments (doctor_id, start_at);
