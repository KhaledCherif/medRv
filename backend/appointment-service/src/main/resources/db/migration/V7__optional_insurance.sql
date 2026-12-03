ALTER TABLE appointments ALTER COLUMN eligibility_check_id DROP NOT NULL;
ALTER TABLE booking_attempts ALTER COLUMN eligibility_check_id DROP NOT NULL;
ALTER TABLE booking_attempts ADD COLUMN slot_start_at TIMESTAMP WITH TIME ZONE;
