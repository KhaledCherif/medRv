CREATE TABLE doctor_profiles (
    doctor_id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    bio VARCHAR(3000),
    phone VARCHAR(40),
    timezone VARCHAR(100)
);
CREATE TABLE specialties (
    specialty_id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE
);
CREATE TABLE doctor_specialties (
    doctor_id UUID NOT NULL REFERENCES doctor_profiles(doctor_id),
    specialty_id UUID NOT NULL REFERENCES specialties(specialty_id),
    PRIMARY KEY (doctor_id, specialty_id)
);
INSERT INTO specialties (specialty_id, name) VALUES
('4d4ab929-2358-44e2-8e06-7d57c8220a16', 'Médecine générale'),
('d4b81482-33f2-4ba8-a9ed-7b0b8de7a182', 'Cardiologie'),
('781a661f-517c-4843-9f95-972a31d9e7b8', 'Pédiatrie'),
('9a151c80-98a9-4bb2-a9ed-e15a1d5c829a', 'Dermatologie');
