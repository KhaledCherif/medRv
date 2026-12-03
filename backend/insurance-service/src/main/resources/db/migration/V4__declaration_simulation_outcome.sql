ALTER TABLE eligibility_checks ADD COLUMN declaration_simulation VARCHAR(16) CHECK (declaration_simulation IN ('ACCEPTED', 'REJECTED', 'UNAVAILABLE'));
