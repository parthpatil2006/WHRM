-- V2: Add performance and lookup indexes

-- users
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

-- patient_profiles
CREATE UNIQUE INDEX IF NOT EXISTS idx_patient_profiles_user_id ON patient_profiles(user_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_patient_profiles_whrm_id ON patient_profiles(whrm_id);

-- doctor_profiles
CREATE UNIQUE INDEX IF NOT EXISTS idx_doctor_profiles_user_id ON doctor_profiles(user_id);
CREATE INDEX IF NOT EXISTS idx_doctor_profiles_verified ON doctor_profiles(verified);

-- allergies, conditions, medications
CREATE INDEX IF NOT EXISTS idx_allergies_patient_id ON allergies(patient_id);
CREATE INDEX IF NOT EXISTS idx_conditions_patient_id ON conditions(patient_id);
CREATE INDEX IF NOT EXISTS idx_medications_patient_id ON medications(patient_id);

-- health_records
CREATE INDEX IF NOT EXISTS idx_health_records_patient_id ON health_records(patient_id);
CREATE INDEX IF NOT EXISTS idx_health_records_author_user_id ON health_records(author_user_id);
CREATE INDEX IF NOT EXISTS idx_health_records_type ON health_records(type);
CREATE INDEX IF NOT EXISTS idx_health_records_record_date ON health_records(record_date);

-- record_versions
CREATE INDEX IF NOT EXISTS idx_record_versions_health_record_id ON record_versions(record_id);

-- consents
CREATE INDEX IF NOT EXISTS idx_consents_patient_id ON consents(patient_id);
CREATE INDEX IF NOT EXISTS idx_consents_doctor_user_id ON consents(doctor_user_id);
CREATE INDEX IF NOT EXISTS idx_consents_status ON consents(status);

-- emergency_tokens
CREATE UNIQUE INDEX IF NOT EXISTS idx_emergency_tokens_token_hash ON emergency_tokens(token_hash) WHERE revoked = false;
CREATE INDEX IF NOT EXISTS idx_emergency_tokens_patient_id ON emergency_tokens(patient_id);

-- emergency_access_events
CREATE INDEX IF NOT EXISTS idx_emergency_access_events_token_id ON emergency_access_events(token_id);
CREATE INDEX IF NOT EXISTS idx_emergency_access_events_patient_id ON emergency_access_events(patient_id);
CREATE INDEX IF NOT EXISTS idx_emergency_access_events_created_at ON emergency_access_events(created_at);
CREATE INDEX IF NOT EXISTS idx_emergency_access_events_reviewed ON emergency_access_events(reviewed);

-- audit_log
CREATE INDEX IF NOT EXISTS idx_audit_log_actor_user_id ON audit_log(actor_user_id);
CREATE INDEX IF NOT EXISTS idx_audit_log_event_type ON audit_log(event_type);
CREATE INDEX IF NOT EXISTS idx_audit_log_target_resource_id ON audit_log(target_resource_id);
CREATE INDEX IF NOT EXISTS idx_audit_log_created_at ON audit_log(created_at);

-- outbox_notifications
CREATE INDEX IF NOT EXISTS idx_outbox_notifications_status ON outbox_notifications(status);
CREATE INDEX IF NOT EXISTS idx_outbox_notifications_created_at ON outbox_notifications(created_at);

-- refresh_tokens
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_token_hash ON refresh_tokens(token_hash);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_family_id ON refresh_tokens(family_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_id ON refresh_tokens(user_id);
