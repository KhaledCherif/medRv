CREATE TABLE patient_profiles (
    patient_id UUID PRIMARY KEY,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    phone VARCHAR(40),
    date_of_birth DATE,
    address VARCHAR(500)
);
