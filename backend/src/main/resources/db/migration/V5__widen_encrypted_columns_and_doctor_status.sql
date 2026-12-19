-- V5: Widen AES-256-GCM encrypted columns on patient_profiles to TEXT,
-- add optional contact/insurer emails for emergency outbox alerts,
-- and add rejection tracking on doctor_profiles.
ALTER TABLE patient_profiles
    ALTER COLUMN emergency_contact_name TYPE TEXT,
    ALTER COLUMN emergency_contact_phone TYPE TEXT,
    ALTER COLUMN insurer_name TYPE TEXT,
    ALTER COLUMN insurer_policy_number TYPE TEXT,
    ADD COLUMN IF NOT EXISTS emergency_contact_email TEXT NULL,
    ADD COLUMN IF NOT EXISTS insurer_email TEXT NULL;

ALTER TABLE doctor_profiles
    ADD COLUMN IF NOT EXISTS rejected BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMPTZ NULL;
