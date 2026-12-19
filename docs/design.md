# WHRM — World Health Record Management
## Technical Design Document

---

## 1. Architecture

### 1.1 Style: Modular Monolith, Package-by-Feature

WHRM is built as a modular monolith. The codebase is split into self-contained feature modules; no module reaches into another module's internal packages. This keeps deployment simple (one JAR, one Docker service) while allowing the modules to be extracted into separate services later without changing their internal logic.

### 1.2 Modules

| Module | Responsibility |
|--------|---------------|
| `auth` | Registration, login, JWT issuance, refresh-token rotation, password reset, account lockout. |
| `users` | User account entity, role management, soft-delete, email verification. |
| `patients` | Patient profile, WHRM ID generation, QR card, emergency token. |
| `records` | Allergies, conditions, medications, health records, record versioning, file attachments. |
| `consent` | Consent request lifecycle, state machine, scope enforcement. |
| `emergency` | Public emergency endpoint, break-glass flow, outbox alerting, anomaly detection. |
| `audit` | Append-only audit log, patient and admin query endpoints. |
| `notifications` | Outbox table, scheduled worker, `NotificationChannel` interface, Mailpit adapter. |
| `reports` | PDF and CSV generation for patient and admin reports. |
| `admin` | Doctor verification queue, user management, system health, admin-scoped report endpoints. |

### 1.3 Layer Architecture (per module)

```
Controller  (HTTP layer)
  │  Accepts and validates DTOs only. Never exposes entities.
  │  Delegates all logic to the service.
  ▼
Service  (business layer)
  │  Owns transactions (@Transactional). Enforces business rules and consent checks.
  │  Maps between DTOs and entities. Entities never leave this layer.
  ▼
Repository  (data layer)
     Spring Data JPA interfaces. Named queries or @Query for complex reads.
     Never contains business logic.
```

Entities are internal to the service layer. Controllers receive and return DTOs (Java records). Mappers (MapStruct) convert between the two inside the service.

---

## 2. Data Model

All tables use UUID primary keys (`uuid` type in PostgreSQL). Every table carries `created_at TIMESTAMPTZ NOT NULL DEFAULT now()` and `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`. Soft-deletable tables carry `deleted_at TIMESTAMPTZ NULL`. All foreign keys have an index.

### 2.1 `users`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `email` | VARCHAR(255) | NOT NULL | UNIQUE, indexed |
| `password_hash` | VARCHAR(255) | NOT NULL | Argon2id or BCrypt-12 |
| `role` | VARCHAR(20) | NOT NULL | ENUM: PATIENT, DOCTOR, ADMIN |
| `email_verified` | BOOLEAN | NOT NULL | DEFAULT false |
| `email_verification_token` | VARCHAR(255) | NULL | Hashed; cleared after use |
| `email_verification_expires_at` | TIMESTAMPTZ | NULL | — |
| `locked_until` | TIMESTAMPTZ | NULL | NULL = not locked |
| `failed_login_attempts` | INT | NOT NULL | DEFAULT 0 |
| `deleted_at` | TIMESTAMPTZ | NULL | Soft delete |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `email` (UNIQUE), `role`.

### 2.2 `patient_profiles`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `user_id` | UUID | NOT NULL | FK → users.id, UNIQUE |
| `whrm_id` | VARCHAR(20) | NOT NULL | UNIQUE, format `WHRM-YYYY-NNNNNN` |
| `full_name` | VARCHAR(255) | NOT NULL | — |
| `date_of_birth` | DATE | NOT NULL | — |
| `gender` | VARCHAR(20) | NULL | — |
| `blood_group` | VARCHAR(10) | NULL | e.g. A+, O- |
| `address` | TEXT | NULL | AES-GCM encrypted |
| `emergency_contact_name` | VARCHAR(255) | NULL | AES-GCM encrypted |
| `emergency_contact_phone` | VARCHAR(20) | NULL | AES-GCM encrypted |
| `insurer_name` | VARCHAR(255) | NULL | AES-GCM encrypted |
| `insurer_policy_number` | VARCHAR(100) | NULL | AES-GCM encrypted |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `user_id` (UNIQUE), `whrm_id` (UNIQUE).

### 2.3 `doctor_profiles`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `user_id` | UUID | NOT NULL | FK → users.id, UNIQUE |
| `full_name` | VARCHAR(255) | NOT NULL | — |
| `registration_number` | VARCHAR(100) | NOT NULL | Medical council reg. number |
| `specialisation` | VARCHAR(255) | NULL | — |
| `verified` | BOOLEAN | NOT NULL | DEFAULT false |
| `verified_at` | TIMESTAMPTZ | NULL | Set by admin on approval |
| `verified_by` | UUID | NULL | FK → users.id (admin) |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `user_id` (UNIQUE), `verified`.

### 2.4 `allergies`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `substance` | VARCHAR(255) | NOT NULL | — |
| `reaction` | TEXT | NULL | — |
| `severity` | VARCHAR(20) | NULL | MILD, MODERATE, SEVERE |
| `deleted_at` | TIMESTAMPTZ | NULL | Soft delete |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`.

### 2.5 `conditions`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `name` | VARCHAR(255) | NOT NULL | — |
| `icd_code` | VARCHAR(20) | NULL | ICD-10 or ICD-11 code |
| `diagnosed_at` | DATE | NULL | — |
| `notes` | TEXT | NULL | — |
| `deleted_at` | TIMESTAMPTZ | NULL | Soft delete |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`.

### 2.6 `medications`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `name` | VARCHAR(255) | NOT NULL | — |
| `dosage` | VARCHAR(100) | NULL | e.g. 500mg |
| `frequency` | VARCHAR(100) | NULL | e.g. twice daily |
| `start_date` | DATE | NULL | — |
| `end_date` | DATE | NULL | NULL = ongoing |
| `prescribing_doctor` | VARCHAR(255) | NULL | Free text; not FK (doctor may be external) |
| `deleted_at` | TIMESTAMPTZ | NULL | Soft delete |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`.

### 2.7 `health_records`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `type` | VARCHAR(30) | NOT NULL | ENUM: REPORT, PRESCRIPTION, VISIT_NOTE, VACCINATION |
| `title` | VARCHAR(500) | NOT NULL | — |
| `record_date` | DATE | NOT NULL | Date of the clinical event |
| `notes` | TEXT | NULL | — |
| `author_user_id` | UUID | NOT NULL | FK → users.id |
| `file_reference` | VARCHAR(500) | NULL | Stored file path / key |
| `file_original_name` | VARCHAR(255) | NULL | Original filename for download |
| `file_mime_type` | VARCHAR(100) | NULL | — |
| `current_version` | INT | NOT NULL | DEFAULT 1 |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`, `type`, `record_date`.

### 2.8 `record_versions`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `record_id` | UUID | NOT NULL | FK → health_records.id |
| `version_number` | INT | NOT NULL | Monotonically increasing |
| `snapshot_json` | TEXT | NOT NULL | Full record state at this version (JSON) |
| `changed_by` | UUID | NOT NULL | FK → users.id |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `record_id`, UNIQUE(`record_id`, `version_number`).

### 2.9 `consents`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `doctor_user_id` | UUID | NOT NULL | FK → users.id |
| `status` | VARCHAR(20) | NOT NULL | ENUM: PENDING, ACTIVE, REJECTED, REVOKED, EXPIRED |
| `scope` | VARCHAR(20) | NOT NULL | ENUM: FULL, SELECTIVE |
| `scope_record_types` | VARCHAR(255) | NULL | Comma-separated record types when scope = SELECTIVE |
| `requested_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `expires_at` | TIMESTAMPTZ | NULL | NULL = never (not recommended) |
| `responded_at` | TIMESTAMPTZ | NULL | When patient approved/rejected |
| `revoked_at` | TIMESTAMPTZ | NULL | When patient revoked |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`, `doctor_user_id`, `status`.

### 2.10 `emergency_tokens`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `token_hash` | VARCHAR(255) | NOT NULL | SHA-256 of the opaque random token |
| `revoked` | BOOLEAN | NOT NULL | DEFAULT false |
| `revoked_at` | TIMESTAMPTZ | NULL | — |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`, `token_hash` (UNIQUE on active tokens — partial index where `revoked = false`).

### 2.11 `emergency_access_events`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `token_id` | UUID | NOT NULL | FK → emergency_tokens.id |
| `patient_id` | UUID | NOT NULL | FK → patient_profiles.id |
| `access_type` | VARCHAR(30) | NOT NULL | ENUM: QR_SCAN, BREAK_GLASS |
| `actor_user_id` | UUID | NULL | NULL for anonymous QR scans; set for break-glass |
| `break_glass_reason` | TEXT | NULL | Required for BREAK_GLASS type |
| `ip_address` | VARCHAR(45) | NULL | — |
| `reviewed` | BOOLEAN | NOT NULL | DEFAULT false |
| `reviewed_by` | UUID | NULL | FK → users.id (admin) |
| `reviewed_at` | TIMESTAMPTZ | NULL | — |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `patient_id`, `token_id`, `created_at`, `reviewed`.

### 2.12 `audit_log`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `event_type` | VARCHAR(60) | NOT NULL | e.g. LOGIN_SUCCESS, RECORD_READ, CONSENT_GRANTED |
| `actor_user_id` | UUID | NULL | NULL for anonymous emergency scans |
| `target_resource_type` | VARCHAR(60) | NULL | e.g. HEALTH_RECORD, CONSENT |
| `target_resource_id` | UUID | NULL | — |
| `outcome` | VARCHAR(20) | NOT NULL | SUCCESS or FAILURE |
| `ip_address` | VARCHAR(45) | NULL | — |
| `correlation_id` | VARCHAR(36) | NULL | UUID from X-Correlation-ID header |
| `detail` | JSONB | NULL | Extra event-specific fields |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `actor_user_id`, `event_type`, `created_at`, `target_resource_id`.
**No `updated_at` column** — append-only; the application DB user has no UPDATE or DELETE privilege on this table (see section 9).

### 2.13 `outbox_notifications`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `channel` | VARCHAR(30) | NOT NULL | EMAIL (future: SMS, PUSH) |
| `recipient` | VARCHAR(255) | NOT NULL | Email address |
| `subject` | VARCHAR(500) | NOT NULL | — |
| `body` | TEXT | NOT NULL | HTML or plain text |
| `status` | VARCHAR(20) | NOT NULL | PENDING, SENT, FAILED |
| `attempts` | INT | NOT NULL | DEFAULT 0 |
| `last_attempted_at` | TIMESTAMPTZ | NULL | — |
| `sent_at` | TIMESTAMPTZ | NULL | — |
| `error_message` | TEXT | NULL | Last error |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `status`, `created_at` (for scheduler query: WHERE status IN ('PENDING','FAILED') AND attempts < 5 ORDER BY created_at).

### 2.14 `refresh_tokens`

| Column | Type | Nullable | Notes |
|--------|------|----------|-------|
| `id` | UUID | NOT NULL | PK |
| `user_id` | UUID | NOT NULL | FK → users.id |
| `token_hash` | VARCHAR(255) | NOT NULL | SHA-256 of the cookie value |
| `family_id` | UUID | NOT NULL | All tokens issued from one login share a family_id |
| `revoked` | BOOLEAN | NOT NULL | DEFAULT false |
| `revoked_at` | TIMESTAMPTZ | NULL | — |
| `expires_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() + 7 days |
| `created_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |
| `updated_at` | TIMESTAMPTZ | NOT NULL | DEFAULT now() |

Indexes: `user_id`, `token_hash` (UNIQUE), `family_id`.

---

## 3. API Design

All endpoints are versioned under `/api/v1`. Every response uses the `Content-Type: application/json` header. Errors use [RFC 7807 Problem Details](https://www.rfc-editor.org/rfc/rfc7807). Every request and response carries a `X-Correlation-ID` header (server generates one if the client omits it).

### 3.1 Error Format (RFC 7807)

```json
{
  "type": "https://whrm.example.com/errors/validation-failed",
  "title": "Validation Failed",
  "status": 422,
  "detail": "email: must be a valid email address",
  "instance": "/api/v1/auth/register",
  "correlationId": "a1b2c3d4-..."
}
```

### 3.2 Pagination

Cursor-based for time-ordered unbounded sets (audit log, emergency events):
```json
{
  "data": [...],
  "nextCursor": "2026-01-15T10:00:00Z_uuid",
  "hasMore": true
}
```

Page-based for bounded sets (doctor lists, record lists):
```json
{
  "data": [...],
  "page": 1,
  "pageSize": 20,
  "totalElements": 45,
  "totalPages": 3
}
```

### 3.3 Auth Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| POST | `/api/v1/auth/register` | None | `{ email, password, role }` | `201 UserDto` | Role: PATIENT or DOCTOR only |
| POST | `/api/v1/auth/verify-email` | None | `{ token }` | `200` | Verifies email token |
| POST | `/api/v1/auth/login` | None | `{ email, password }` | `200 { accessToken, user }` + cookie | Sets httpOnly refresh cookie |
| POST | `/api/v1/auth/refresh` | Cookie | — | `200 { accessToken }` + cookie | Rotating refresh |
| POST | `/api/v1/auth/logout` | Bearer | — | `204` | Revokes refresh family |
| POST | `/api/v1/auth/password-reset/request` | None | `{ email }` | `200` | Always 200 (no enumeration) |
| POST | `/api/v1/auth/password-reset/confirm` | None | `{ token, newPassword }` | `200` | — |

Error codes: `400` bad input, `401` bad credentials, `403` account locked / unverified, `409` email already registered, `429` rate limited.

### 3.4 Patient Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| POST | `/api/v1/patients/me/profile` | PATIENT | `PatientProfileCreateDto` | `201 PatientProfileDto` | One profile per user |
| GET | `/api/v1/patients/me/profile` | PATIENT | — | `200 PatientProfileDto` | — |
| PUT | `/api/v1/patients/me/profile` | PATIENT | `PatientProfileUpdateDto` | `200 PatientProfileDto` | — |
| GET | `/api/v1/patients/me/qr-card` | PATIENT | — | `200 image/png` | QR card PNG |
| GET | `/api/v1/patients/me/emergency-token` | PATIENT | — | `200 { token }` | Returns plaintext token once |
| POST | `/api/v1/patients/me/emergency-token/regenerate` | PATIENT | — | `200 { token }` | Revokes old, issues new |
| GET | `/api/v1/patients/lookup/{whrmId}` | DOCTOR (verified) | — | `200 { whrmId, fullName }` | No medical data |

Error codes: `404` patient not found, `409` profile already exists, `403` unverified doctor.

### 3.5 Records Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| GET | `/api/v1/patients/me/allergies` | PATIENT | — | `200 Page<AllergyDto>` | — |
| POST | `/api/v1/patients/me/allergies` | PATIENT or DOCTOR (consent) | `AllergyCreateDto` | `201 AllergyDto` | — |
| PUT | `/api/v1/patients/me/allergies/{id}` | PATIENT or DOCTOR (consent) | `AllergyUpdateDto` | `200 AllergyDto` | — |
| DELETE | `/api/v1/patients/me/allergies/{id}` | PATIENT | — | `204` | Soft delete |
| GET | `/api/v1/patients/me/conditions` | PATIENT | — | `200 Page<ConditionDto>` | — |
| POST | `/api/v1/patients/me/conditions` | PATIENT or DOCTOR (consent) | `ConditionCreateDto` | `201 ConditionDto` | — |
| PUT | `/api/v1/patients/me/conditions/{id}` | PATIENT or DOCTOR (consent) | `ConditionUpdateDto` | `200 ConditionDto` | — |
| DELETE | `/api/v1/patients/me/conditions/{id}` | PATIENT | — | `204` | Soft delete |
| GET | `/api/v1/patients/me/medications` | PATIENT | — | `200 Page<MedicationDto>` | — |
| POST | `/api/v1/patients/me/medications` | PATIENT or DOCTOR (consent) | `MedicationCreateDto` | `201 MedicationDto` | — |
| PUT | `/api/v1/patients/me/medications/{id}` | PATIENT or DOCTOR (consent) | `MedicationUpdateDto` | `200 MedicationDto` | — |
| DELETE | `/api/v1/patients/me/medications/{id}` | PATIENT | — | `204` | Soft delete |
| GET | `/api/v1/patients/me/records` | PATIENT | — | `200 Page<HealthRecordDto>` | Paginated, page-based |
| POST | `/api/v1/patients/me/records` | PATIENT or DOCTOR (consent) | `multipart/form-data` | `201 HealthRecordDto` | File optional |
| GET | `/api/v1/patients/me/records/{id}` | PATIENT or DOCTOR (consent) | — | `200 HealthRecordDto` | — |
| GET | `/api/v1/patients/me/records/{id}/versions` | PATIENT | — | `200 List<RecordVersionDto>` | — |
| GET | `/api/v1/patients/me/records/{id}/file` | PATIENT or DOCTOR (consent) | — | `200 file bytes` | Streams file |
| GET | `/api/v1/patients/{patientId}/records` | DOCTOR (consent) | — | `200 Page<HealthRecordDto>` | Doctor reads other patient |
| POST | `/api/v1/patients/{patientId}/records` | DOCTOR (consent) | `multipart/form-data` | `201 HealthRecordDto` | Doctor adds to patient |

Error codes: `400` validation, `403` no consent / wrong ownership, `404` not found, `413` file too large, `415` unsupported file type.

### 3.6 Consent Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| POST | `/api/v1/consent/request` | DOCTOR (verified) | `ConsentRequestDto` | `201 ConsentDto` | Doctor requests access |
| GET | `/api/v1/consent/patient/pending` | PATIENT | — | `200 List<ConsentDto>` | Pending requests for patient |
| GET | `/api/v1/consent/patient/active` | PATIENT | — | `200 List<ConsentDto>` | Active consents |
| POST | `/api/v1/consent/{id}/approve` | PATIENT | — | `200 ConsentDto` | — |
| POST | `/api/v1/consent/{id}/reject` | PATIENT | — | `200 ConsentDto` | — |
| POST | `/api/v1/consent/{id}/revoke` | PATIENT | — | `200 ConsentDto` | — |
| GET | `/api/v1/consent/doctor/my-requests` | DOCTOR | — | `200 List<ConsentDto>` | Doctor views their own requests |

Error codes: `403` wrong role or already responded, `404` consent not found, `409` active consent already exists.

### 3.7 Emergency Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| GET | `/api/v1/emergency/{token}` | None (public) | — | `200 EmergencyViewDto` | Critical data only |
| POST | `/api/v1/emergency/break-glass` | DOCTOR (verified) | `{ whrmId, reason }` | `201 BreakGlassResponseDto` | 2h access, fully audited |

Error codes: `404` invalid/revoked token, `429` rate limited.

### 3.8 Audit Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| GET | `/api/v1/patients/me/audit` | PATIENT | `?cursor=&limit=50` | `200 Cursor<AuditLogDto>` | Own log, cursor-paged |
| GET | `/api/v1/admin/audit` | ADMIN | `?from=&to=&userId=&eventType=&cursor=` | `200 Cursor<AuditLogDto>` | Full log, cursor-paged |

### 3.9 Reports Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| GET | `/api/v1/patients/me/report/pdf` | PATIENT | — | `200 application/pdf` | Health summary |
| GET | `/api/v1/patients/me/export/csv` | PATIENT | — | `200 text/csv` | Full data export |
| GET | `/api/v1/admin/reports/emergency` | ADMIN | `?from=&to=&format=csv|pdf` | `200 file` | Emergency report |
| GET | `/api/v1/admin/reports/audit` | ADMIN | `?from=&to=&format=csv|pdf` | `200 file` | Audit report |

### 3.10 Admin Module Endpoints

| Method | Path | Auth | Request Body | Response | Notes |
|--------|------|------|-------------|----------|-------|
| GET | `/api/v1/admin/doctors/unverified` | ADMIN | `?page=&size=` | `200 Page<DoctorProfileDto>` | — |
| POST | `/api/v1/admin/doctors/{id}/approve` | ADMIN | — | `200 DoctorProfileDto` | Sets verified = true |
| POST | `/api/v1/admin/doctors/{id}/reject` | ADMIN | — | `200 DoctorProfileDto` | — |
| GET | `/api/v1/admin/users` | ADMIN | `?page=&size=` | `200 Page<UserDto>` | — |
| DELETE | `/api/v1/admin/users/{id}` | ADMIN | — | `204` | Soft delete |
| GET | `/api/v1/admin/emergency-events` | ADMIN | `?reviewed=false&cursor=` | `200 Cursor<EmergencyEventDto>` | — |
| POST | `/api/v1/admin/emergency-events/{id}/review` | ADMIN | — | `200 EmergencyEventDto` | Mark reviewed |

---

## 4. Authentication & Security

### 4.1 JWT Flow

1. Client POSTs credentials to `/api/v1/auth/login`.
2. Server verifies password hash, checks lockout, checks email verified.
3. Server issues:
   - **Access token** (JWT, 15-minute TTL, signed RS256 or HS256 from env key). Payload: `{ sub: userId, role, jti, exp }`. Returned in response body.
   - **Refresh token** (opaque UUID). Stored hashed (SHA-256) in `refresh_tokens`, linked to a `family_id`. Set as httpOnly, Secure, SameSite=Strict cookie; never in response body.
4. On `/api/v1/auth/refresh`: server reads refresh cookie, looks up hash in `refresh_tokens`, checks not revoked and not expired.
   - **If valid**: revoke current token row, issue new token (same `family_id`), set new cookie, return new access token.
   - **If token already revoked (reuse detected)**: revoke all tokens in the same `family_id`, return `401`. User must log in again.
5. On logout: revoke all tokens in the current token's `family_id`.

### 4.2 Password Hashing

Argon2id parameters: memory 65536 KB (64 MB), iterations 3, parallelism 1. BCrypt cost 12 is the fallback when native Argon2 libraries are unavailable. The `IdentityProvider` interface allows future credential verification strategies without touching auth service code.

### 4.3 Account Lockout

After 5 consecutive failed logins: set `locked_until = now() + 15 minutes`. All login attempts while locked return `403` with a generic message; the remaining lock duration is not revealed.

### 4.4 Password Policy

Enforced by Bean Validation on the DTO: minimum 12 characters, at least one uppercase (A-Z), one lowercase (a-z), one digit (0-9), one special character (`!@#$%^&*()-_=+[]{}|;:,.<>?`).

### 4.5 Rate Limiting with Bucket4j

Bucket4j in-memory buckets, keyed by IP (from `X-Forwarded-For` or `RemoteAddr`).

| Endpoint | Limit |
|----------|-------|
| POST `/api/v1/auth/login` | 5 req/min per IP |
| POST `/api/v1/auth/register` | 3 req/min per IP |
| POST `/api/v1/auth/password-reset/request` | 3 req/min per IP |
| GET `/api/v1/emergency/{token}` | 20 req/min per IP |

Rate-limited responses return `429 Too Many Requests` with `Retry-After` header.

### 4.6 AES-GCM Field Encryption

Fields encrypted: `patient_profiles.address`, `emergency_contact_name`, `emergency_contact_phone`, `insurer_name`, `insurer_policy_number`.

Encryption: AES-256-GCM, random 12-byte IV prepended to ciphertext, stored as Base64. Key read from `FIELD_ENCRYPTION_KEY` environment variable (32-byte hex string). An `EncryptionService` bean wraps the JCE `AES/GCM/NoPadding` cipher; it is injected into the patient service and called before persistence and after retrieval.

### 4.7 `IdentityProvider` Interface

```java
public interface IdentityProvider {
    boolean verify(String userId, VerificationContext context);
    String getProviderType(); // "PASSWORD", "AADHAAR", "OTP", "FACE"
}
```

The `PasswordIdentityProvider` is the only implementation shipped. Future Aadhaar, OTP, or face-ID providers implement this interface and are registered as Spring beans; the auth service calls the provider chain without modification.

---

## 5. Consent Model

### 5.1 State Machine

```
                    patient approves
  PENDING  ───────────────────────────► ACTIVE
     │                                    │
     │ patient rejects                    │ patient revokes
     ▼                                    ▼
  REJECTED                            REVOKED

                    expiry passes
  ACTIVE   ────────────────────────────► EXPIRED
```

Transitions not in this diagram are illegal and return `409 Conflict`.

### 5.2 Scope Types

| Scope | Meaning |
|-------|---------|
| `FULL` | Doctor may read and write all record types. |
| `SELECTIVE` | Doctor may read/write only the record types listed in `scope_record_types`. |

### 5.3 Duration Options

24 hours, 7 days, 30 days, or a custom ISO-8601 datetime provided by the doctor in the request. The service sets `expires_at` accordingly. The consent expiry is checked on every resource-access request; a request arriving 1 ms after expiry is rejected.

### 5.4 Enforcement

A `ConsentGuard` service method is called by every record-access service method before any data is returned to a doctor. It queries: `SELECT status, expires_at, scope FROM consents WHERE patient_id = ? AND doctor_user_id = ?`. If no row exists, status ≠ ACTIVE, or `expires_at < now()`, or the requested record type is out of scope, it throws `ConsentViolationException`, which the exception handler maps to `403`.

---

## 6. Emergency Access

### 6.1 QR Token Lifecycle

1. **Generate**: on patient profile creation, generate a 32-byte cryptographically random token (SecureRandom), store SHA-256 hash in `emergency_tokens`, return plaintext token to patient once.
2. **Store**: only the hash is persisted. The plaintext is never stored.
3. **Validate**: public endpoint receives plaintext token, hashes it, queries `emergency_tokens WHERE token_hash = ? AND revoked = false`.
4. **Revoke**: set `revoked = true`, `revoked_at = now()`.
5. **Regenerate**: revoke current row (step 4), generate a new token (step 1).

### 6.2 Public Emergency Endpoint Contract

`GET /api/v1/emergency/{token}` — no authentication required.

Returns only `EmergencyViewDto`:

```json
{
  "fullName": "Priya Sharma",
  "age": 34,
  "bloodGroup": "B+",
  "allergies": ["Penicillin – anaphylaxis"],
  "chronicConditions": ["Type 2 Diabetes", "Hypertension"],
  "criticalMedications": ["Metformin 500mg twice daily"],
  "emergencyContactName": "Rahul Sharma",
  "emergencyContactPhone": "+91-98765-43210"
}
```

No WHRM ID, no insurer data, no record details, no dates.

### 6.3 Outbox Alert Flow

When an emergency access event is logged, the emergency service writes one or more rows to `outbox_notifications` within the same database transaction:
- One notification to each emergency contact email.
- One notification to the insurer email (if on file).
- The outbox worker (see section 7) sends them asynchronously.

### 6.4 Break-Glass Flow

1. Verified doctor calls `POST /api/v1/emergency/break-glass` with `{ whrmId, reason }`.
2. Service looks up the patient, creates an `emergency_access_events` row (`access_type = BREAK_GLASS`, `actor_user_id = doctor`).
3. Issues a time-limited (2-hour) consent entry with `scope = FULL` and `expires_at = now() + 2h`. This reuses the consent enforcement path for record access.
4. Queues outbox notifications to the patient, all emergency contacts, and insurer.
5. Flags the event as requiring admin review (`reviewed = false`).
6. Returns `BreakGlassResponseDto { patientName, whrmId, accessExpiresAt }`.

### 6.5 Anomaly Detection

A scheduled task (every 5 minutes) or a post-persist hook counts `emergency_access_events` for each `token_id` in the past 60 minutes. If the count exceeds 10, it inserts an `audit_log` row with `event_type = EMERGENCY_ANOMALY` and queues an admin-alert notification.

---

## 7. Outbox Pattern

### 7.1 Guarantee

Notifications are always written to `outbox_notifications` in the same database transaction as the business event. If the transaction rolls back, the notification is not queued. The outbox worker runs outside the main request thread and is the only component that sends external emails.

### 7.2 Outbox Worker

A Spring `@Scheduled` task runs every 30 seconds. It queries:

```sql
SELECT * FROM outbox_notifications
WHERE status IN ('PENDING', 'FAILED') AND attempts < 5
ORDER BY created_at
LIMIT 50;
```

For each row, it calls the `NotificationChannel` implementation, then updates `status`, `attempts`, `last_attempted_at`, and `sent_at` / `error_message`.

### 7.3 Retry Policy

Exponential back-off: attempt 1 immediately, attempt 2 after 1 min, attempt 3 after 2 min, attempt 4 after 4 min, attempt 5 after 8 min. After 5 failures the row is left in `FAILED` status for manual inspection.

### 7.4 `NotificationChannel` Interface

```java
public interface NotificationChannel {
    String getChannelType(); // "EMAIL"
    void send(OutboxNotification notification) throws NotificationException;
}
```

`MailpitEmailChannel` implements this interface and sends via Spring Mail (SMTP). An SMS adapter or push adapter implements the same interface and is registered as a Spring bean; the worker dispatches by `channel` column value.

---

## 8. File Uploads

### 8.1 `StorageService` Interface

```java
public interface StorageService {
    StoredFile store(InputStream data, String originalFilename, String mimeType) throws StorageException;
    InputStream retrieve(String fileReference) throws StorageException;
    void delete(String fileReference) throws StorageException;
}
```

`LocalStorageService` stores files in a directory configured by `STORAGE_LOCAL_PATH` env var. Files are stored under a UUID filename with the original extension. An S3 adapter implements the same interface; it is wired by setting `STORAGE_PROVIDER=s3` and providing the relevant env vars.

### 8.2 Constraints

- Allowed MIME types: `application/pdf`, `image/jpeg`, `image/png`.
- Maximum size: 10 MB (also enforced by Spring Boot `spring.servlet.multipart.max-file-size`).
- Random stored name: `UUID.randomUUID() + "." + extension`; original filename is stored in `health_records.file_original_name` for download.

### 8.3 Virus-Scan Hook Interface

```java
public interface VirusScanService {
    ScanResult scan(InputStream data) throws ScanException;
}
```

`NoopVirusScanService` is the default implementation (passes all files). A ClamAV-backed implementation can replace it. The upload service calls `scan()` before `store()`; a `ScanResult.INFECTED` result throws `400 Bad Request`.

---

## 9. Audit Log

### 9.1 Append-Only Guarantee

A Flyway migration runs:

```sql
REVOKE UPDATE, DELETE ON TABLE audit_log FROM whrm_app_user;
```

The application database role (`whrm_app_user`) retains only INSERT and SELECT on `audit_log`. Any attempt to UPDATE or DELETE (from application code or a bug) will fail at the database level.

### 9.2 What Gets Logged

| Event Type | Trigger |
|-----------|---------|
| `LOGIN_SUCCESS` | Successful login |
| `LOGIN_FAILURE` | Failed login attempt |
| `ACCOUNT_LOCKED` | Account locked after failed attempts |
| `RECORD_READ` | Any health record (or allergy/condition/medication) read |
| `RECORD_WRITE` | Any health record (or allergy/condition/medication) created/updated |
| `FILE_DOWNLOAD` | Record file streamed to client |
| `CONSENT_REQUESTED` | Doctor creates consent request |
| `CONSENT_GRANTED` | Patient approves consent |
| `CONSENT_REJECTED` | Patient rejects consent |
| `CONSENT_REVOKED` | Patient revokes active consent |
| `CONSENT_EXPIRED` | Consent expiry detected |
| `EMERGENCY_ACCESS` | QR token scanned |
| `BREAK_GLASS` | Doctor invokes break-glass |
| `EMERGENCY_ANOMALY` | >10 scans in 60 min |
| `ADMIN_DOCTOR_APPROVED` | Admin verifies doctor |
| `ADMIN_DOCTOR_REJECTED` | Admin rejects doctor |
| `ADMIN_USER_DELETED` | Admin soft-deletes user |
| `PASSWORD_RESET_REQUESTED` | Password reset email sent |
| `PASSWORD_RESET_COMPLETED` | Password successfully reset |

### 9.3 Retention

Audit log entries are retained for a minimum of 7 years. A scheduled batch job (outside MVP scope) can archive rows older than 7 years to cold storage.

---

## 10. Frontend Architecture

### 10.1 Stack

| Component | Technology |
|-----------|-----------|
| Framework | React 18 + TypeScript |
| Build tool | Vite |
| Routing | React Router v6 |
| Data fetching | TanStack Query v5 |
| Forms | React Hook Form + Zod |
| Styling | Tailwind CSS (or CSS Modules; project picks one) |
| Testing | Vitest + React Testing Library |
| E2E testing | Playwright |

### 10.2 Routes

| Path | Component | Access |
|------|-----------|--------|
| `/` | `LandingPage` | Public |
| `/register` | `RegisterPage` | Public |
| `/login` | `LoginPage` | Public |
| `/verify-email` | `EmailVerificationPage` | Public |
| `/forgot-password` | `ForgotPasswordPage` | Public |
| `/reset-password` | `ResetPasswordPage` | Public |
| `/emergency/:token` | `EmergencyViewPage` | Public |
| `/dashboard` | `PatientDashboard` | PATIENT |
| `/dashboard/profile` | `PatientProfilePage` | PATIENT |
| `/dashboard/records` | `PatientRecordsPage` | PATIENT |
| `/dashboard/records/:id` | `RecordDetailPage` | PATIENT |
| `/dashboard/consents` | `PatientConsentsPage` | PATIENT |
| `/dashboard/audit` | `PatientAuditPage` | PATIENT |
| `/doctor` | `DoctorDashboard` | DOCTOR |
| `/doctor/patients` | `DoctorPatientsPage` | DOCTOR |
| `/doctor/patients/:patientId` | `DoctorPatientDetailPage` | DOCTOR |
| `/admin` | `AdminDashboard` | ADMIN |
| `/admin/doctors` | `AdminDoctorQueuePage` | ADMIN |
| `/admin/users` | `AdminUsersPage` | ADMIN |
| `/admin/emergency` | `AdminEmergencyPage` | ADMIN |
| `/admin/audit` | `AdminAuditPage` | ADMIN |
| `*` | `NotFoundPage` | Public |

### 10.3 Three Dashboard Views

**Patient Dashboard** (`/dashboard`): health summary card (blood group, active conditions count, active medications count), recent records list (last 5), active consents with inline revoke button, pending access requests with approve/reject, emergency access history, QR card with download buttons (PNG, PDF).

**Doctor Dashboard** (`/doctor`): active-consent patient list, pending consent requests (send request form), recently viewed patients (last 5, stored in TanStack Query cache), WHRM ID search bar, add-record form (opens when a consent is active).

**Admin Dashboard** (`/admin`): unverified doctor queue with approve/reject, summary cards (total users, total patients, total doctors, emergency events today), emergency events table with mark-reviewed action, audit-log search with filters, system health widget (polls `/actuator/health`).

### 10.4 Data Layer

TanStack Query manages all server state. Each module has a dedicated query file (e.g., `src/features/consent/consent.queries.ts`). Mutations invalidate relevant query keys on success. Zod schemas are shared between form validation and API response parsing.

---

## 11. Infrastructure

### 11.1 Docker Compose Services

```yaml
services:
  api:          # Spring Boot JAR, port 8080
  web:          # Nginx serving Vite build, port 3000; proxies /api to api:8080
  postgres:     # PostgreSQL 16, port 5432
  mailpit:      # Mailpit SMTP trap, port 1025 (SMTP) + 8025 (UI)
```

### 11.2 Environment Variables

| Variable | Used by | Description |
|----------|---------|-------------|
| `SPRING_DATASOURCE_URL` | api | JDBC URL for PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | api | DB username |
| `SPRING_DATASOURCE_PASSWORD` | api | DB password |
| `JWT_SECRET` | api | HS256 signing key (or path to RSA private key for RS256) |
| `JWT_ACCESS_TOKEN_EXPIRY_SECONDS` | api | Default: 900 |
| `JWT_REFRESH_TOKEN_EXPIRY_DAYS` | api | Default: 7 |
| `FIELD_ENCRYPTION_KEY` | api | 32-byte hex AES key for field encryption |
| `CORS_ALLOWED_ORIGINS` | api | Comma-separated allowed origins |
| `SPRING_MAIL_HOST` | api | SMTP host (mailpit in dev) |
| `SPRING_MAIL_PORT` | api | SMTP port (1025 in dev) |
| `SPRING_MAIL_USERNAME` | api | SMTP username |
| `SPRING_MAIL_PASSWORD` | api | SMTP password |
| `MAIL_FROM` | api | From address for outbound emails |
| `APP_BASE_URL` | api | Public base URL for QR codes and email links |
| `STORAGE_PROVIDER` | api | `local` or `s3` |
| `STORAGE_LOCAL_PATH` | api | Absolute path for local file storage |
| `AWS_S3_BUCKET` | api | S3 bucket name (future) |
| `AWS_REGION` | api | AWS region (future) |
| `HIKARI_MAX_POOL_SIZE` | api | Default: 10 |
| `HIKARI_MIN_IDLE` | api | Default: 2 |
| `VITE_API_BASE_URL` | web | Backend API URL for the frontend build |
| `POSTGRES_DB` | postgres | Database name |
| `POSTGRES_USER` | postgres | Superuser username |
| `POSTGRES_PASSWORD` | postgres | Superuser password |

### 11.3 CI Pipeline (GitHub Actions)

Triggered on every push and pull request to `main`:

1. **Checkout** code.
2. **Set up JDK 21** (Temurin distribution).
3. **Cache** Maven/Gradle dependencies.
4. **Lint backend**: Checkstyle with Google Java Style.
5. **Build backend**: `./mvnw clean package -DskipTests` (or Gradle equivalent).
6. **Test backend**: `./mvnw test`; publish Surefire report.
7. **Set up Node 20**.
8. **Cache** npm dependencies.
9. **Lint frontend**: `npm run lint` (ESLint + TypeScript type-check).
10. **Test frontend**: `npm run test` (Vitest).
11. **Build frontend**: `npm run build`.
12. Status badge in README reflects the latest run.

---

## 12. Extensibility Notes

### Redis Caching

The service layer is stateless and all caching hooks are expressed through Spring's `@Cacheable` / `@CacheEvict` annotations with the cache manager defaulting to `ConcurrentMapCacheManager`. Swapping in Redis requires adding `spring-boot-starter-data-redis` and setting `SPRING_CACHE_TYPE=redis` and `SPRING_REDIS_URL` in the environment. No business logic changes.

### Read Replicas

All Spring Data repositories currently use the default `DataSource`. Adding a read replica requires wrapping the two data sources in a `AbstractRoutingDataSource` that routes `@Transactional(readOnly = true)` calls to the replica and writes to the primary. The routing logic is entirely in one Spring configuration class; repository and service code is unchanged.

### Message Queue

The outbox worker currently polls the database on a 30-second schedule. Plugging in Kafka or RabbitMQ means writing a new `OutboxDispatcher` bean that consumes from a topic instead of polling the table, while the outbox write path (inserting to `outbox_notifications` in the same transaction as the business event) stays exactly the same. The `NotificationChannel` interface and all retry/failure tracking remain unchanged.
