-- V1: Create all 14 WHRM tables
-- Order respects FK dependencies.

-- Sequence for WHRM ID generation
CREATE SEQUENCE IF NOT EXISTS whrm_id_seq START 1;

-- 1. users
CREATE TABLE IF NOT EXISTS users (
    id                              UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    email                           VARCHAR(255)    NOT NULL,
    password_hash                   VARCHAR(255)    NOT NULL,
    role                            VARCHAR(20)     NOT NULL,
    email_verified                  BOOLEAN         NOT NULL DEFAULT FALSE,
    email_verification_token        VARCHAR(255)    NULL,
    email_verification_expires_at   TIMESTAMPTZ     NULL,
    locked_until                    TIMESTAMPTZ     NULL,
    failed_login_attempts           INT             NOT NULL DEFAULT 0,
    deleted_at                      TIMESTAMPTZ     NULL,
    created_at                      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at                      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT chk_users_role CHECK (role IN ('PATIENT', 'DOCTOR', 'ADMIN')),
    CONSTRAINT uq_users_email UNIQUE (email)
);

-- 2. patient_profiles
CREATE TABLE IF NOT EXISTS patient_profiles (
    id                      UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID            NOT NULL,
    whrm_id                 VARCHAR(20)     NOT NULL,
    full_name               VARCHAR(255)    NOT NULL,
    date_of_birth           DATE            NOT NULL,
    gender                  VARCHAR(20)     NULL,
    blood_group             VARCHAR(10)     NULL,
    address                 TEXT            NULL,
    emergency_contact_name  VARCHAR(255)    NULL,
    emergency_contact_phone VARCHAR(20)     NULL,
    insurer_name            VARCHAR(255)    NULL,
    insurer_policy_number   VARCHAR(100)    NULL,
    deleted_at              TIMESTAMPTZ     NULL,
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_patient_profiles_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uq_patient_profiles_user_id UNIQUE (user_id),
    CONSTRAINT uq_patient_profiles_whrm_id UNIQUE (whrm_id)
);

-- 3. doctor_profiles
CREATE TABLE IF NOT EXISTS doctor_profiles (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID            NOT NULL,
    full_name           VARCHAR(255)    NOT NULL,
    registration_number VARCHAR(100)    NOT NULL,
    specialisation      VARCHAR(255)    NULL,
    verified            BOOLEAN         NOT NULL DEFAULT FALSE,
    verified_at         TIMESTAMPTZ     NULL,
    verified_by         UUID            NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_doctor_profiles_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_doctor_profiles_verified_by FOREIGN KEY (verified_by) REFERENCES users(id),
    CONSTRAINT uq_doctor_profiles_user_id UNIQUE (user_id)
);

-- 4. allergies
CREATE TABLE IF NOT EXISTS allergies (
    id          UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  UUID            NOT NULL,
    substance   VARCHAR(255)    NOT NULL,
    reaction    TEXT            NULL,
    severity    VARCHAR(20)     NULL,
    deleted_at  TIMESTAMPTZ     NULL,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_allergies_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id),
    CONSTRAINT chk_allergies_severity CHECK (severity IS NULL OR severity IN ('MILD', 'MODERATE', 'SEVERE'))
);

-- 5. conditions
CREATE TABLE IF NOT EXISTS conditions (
    id          UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  UUID            NOT NULL,
    name        VARCHAR(255)    NOT NULL,
    icd_code    VARCHAR(20)     NULL,
    diagnosed_at DATE           NULL,
    notes       TEXT            NULL,
    deleted_at  TIMESTAMPTZ     NULL,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_conditions_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id)
);

-- 6. medications
CREATE TABLE IF NOT EXISTS medications (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id          UUID            NOT NULL,
    name                VARCHAR(255)    NOT NULL,
    dosage              VARCHAR(100)    NULL,
    frequency           VARCHAR(100)    NULL,
    start_date          DATE            NULL,
    end_date            DATE            NULL,
    prescribing_doctor  VARCHAR(255)    NULL,
    deleted_at          TIMESTAMPTZ     NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_medications_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id)
);

-- 7. health_records
CREATE TABLE IF NOT EXISTS health_records (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id          UUID            NOT NULL,
    type                VARCHAR(30)     NOT NULL,
    title               VARCHAR(500)    NOT NULL,
    record_date         DATE            NOT NULL,
    notes               TEXT            NULL,
    author_user_id      UUID            NOT NULL,
    file_reference      VARCHAR(500)    NULL,
    file_original_name  VARCHAR(255)    NULL,
    file_mime_type      VARCHAR(100)    NULL,
    current_version     INT             NOT NULL DEFAULT 1,
    deleted_at          TIMESTAMPTZ     NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_health_records_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id),
    CONSTRAINT fk_health_records_author FOREIGN KEY (author_user_id) REFERENCES users(id),
    CONSTRAINT chk_health_records_type CHECK (
        type IN ('REPORT', 'PRESCRIPTION', 'VISIT_NOTE', 'VACCINATION')
    )
);

-- 8. record_versions
CREATE TABLE IF NOT EXISTS record_versions (
    id              UUID    NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    record_id       UUID    NOT NULL,
    version_number  INT     NOT NULL,
    snapshot_json   TEXT    NOT NULL,
    changed_by      UUID    NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_record_versions_record FOREIGN KEY (record_id) REFERENCES health_records(id),
    CONSTRAINT fk_record_versions_changed_by FOREIGN KEY (changed_by) REFERENCES users(id),
    CONSTRAINT uq_record_versions_record_version UNIQUE (record_id, version_number)
);

-- 9. consents
CREATE TABLE IF NOT EXISTS consents (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id          UUID            NOT NULL,
    doctor_user_id      UUID            NOT NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    scope               VARCHAR(20)     NOT NULL,
    scope_record_types  VARCHAR(255)    NULL,
    requested_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),
    expires_at          TIMESTAMPTZ     NULL,
    responded_at        TIMESTAMPTZ     NULL,
    revoked_at          TIMESTAMPTZ     NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_consents_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id),
    CONSTRAINT fk_consents_doctor_user FOREIGN KEY (doctor_user_id) REFERENCES users(id),
    CONSTRAINT chk_consents_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'REJECTED', 'REVOKED', 'EXPIRED')
    ),
    CONSTRAINT chk_consents_scope CHECK (scope IN ('FULL', 'SELECTIVE'))
);

-- 10. emergency_tokens
CREATE TABLE IF NOT EXISTS emergency_tokens (
    id          UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  UUID            NOT NULL,
    token_hash  VARCHAR(255)    NOT NULL,
    revoked     BOOLEAN         NOT NULL DEFAULT FALSE,
    revoked_at  TIMESTAMPTZ     NULL,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_emergency_tokens_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id)
);

-- 11. emergency_access_events
CREATE TABLE IF NOT EXISTS emergency_access_events (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    token_id            UUID            NOT NULL,
    patient_id          UUID            NOT NULL,
    access_type         VARCHAR(30)     NOT NULL,
    actor_user_id       UUID            NULL,
    break_glass_reason  TEXT            NULL,
    ip_address          VARCHAR(45)     NULL,
    reviewed            BOOLEAN         NOT NULL DEFAULT FALSE,
    reviewed_by         UUID            NULL,
    reviewed_at         TIMESTAMPTZ     NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT fk_emergency_access_events_token FOREIGN KEY (token_id) REFERENCES emergency_tokens(id),
    CONSTRAINT fk_emergency_access_events_patient FOREIGN KEY (patient_id) REFERENCES patient_profiles(id),
    CONSTRAINT fk_emergency_access_events_actor FOREIGN KEY (actor_user_id) REFERENCES users(id),
    CONSTRAINT fk_emergency_access_events_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id),
    CONSTRAINT chk_emergency_access_events_type CHECK (access_type IN ('QR_SCAN', 'BREAK_GLASS'))
);

-- 12. audit_log (append-only — no updated_at)
CREATE TABLE IF NOT EXISTS audit_log (
    id                  UUID        NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    event_type          VARCHAR(60) NOT NULL,
    actor_user_id       UUID        NULL,
    target_resource_type VARCHAR(60) NULL,
    target_resource_id  UUID        NULL,
    outcome             VARCHAR(20) NOT NULL,
    ip_address          VARCHAR(45) NULL,
    correlation_id      VARCHAR(36) NULL,
    detail              JSONB       NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_audit_log_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE'))
);

-- 13. outbox_notifications
CREATE TABLE IF NOT EXISTS outbox_notifications (
    id                  UUID            NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    channel             VARCHAR(30)     NOT NULL DEFAULT 'EMAIL',
    recipient           VARCHAR(255)    NOT NULL,
    subject             VARCHAR(500)    NOT NULL,
    body                TEXT            NOT NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    attempts            INT             NOT NULL DEFAULT 0,
    last_attempted_at   TIMESTAMPTZ     NULL,
    sent_at             TIMESTAMPTZ     NULL,
    error_message       TEXT            NULL,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT chk_outbox_notifications_status CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT chk_outbox_notifications_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH'))
);

-- 14. refresh_tokens
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id          UUID        NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL,
    token_hash  VARCHAR(255) NOT NULL,
    family_id   UUID        NOT NULL,
    revoked     BOOLEAN     NOT NULL DEFAULT FALSE,
    revoked_at  TIMESTAMPTZ NULL,
    expires_at  TIMESTAMPTZ NOT NULL DEFAULT (now() + INTERVAL '7 days'),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash)
);
