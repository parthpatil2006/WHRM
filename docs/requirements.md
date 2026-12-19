# WHRM — World Health Record Management
## Requirements Document

---

## 1. Overview

WHRM is a secure, centralised health record platform for India. It issues every patient one lifetime identifier (WHRM ID), maintains a single longitudinal medical record per patient, and prints that record on a QR health card the patient carries. Doctors access the full record only when the patient explicitly grants consent; in an emergency any person scanning the QR card sees critical-only data, while the patient's family and insurer receive an automated alert. The primary audiences are patients managing their own health data, registered doctors delivering care, and platform administrators operating and auditing the system.

---

## 2. Roles

### 2.1 Role definitions

| Role    | Description |
|---------|-------------|
| PATIENT | An individual who has registered and owns a health record. |
| DOCTOR  | A licensed medical professional who has registered and been verified by an admin. |
| ADMIN   | A platform operator with elevated privileges for system management and audit. |

### 2.2 Permission matrix

#### PATIENT permissions

| Resource | Create | Read | Update | Delete | Notes |
|----------|--------|------|--------|--------|-------|
| Own user account | ✅ | ✅ | ✅ | ✅ (soft) | Email change requires re-verification. |
| Own patient profile | ✅ | ✅ | ✅ | ❌ NEVER | Profile is lifetime; deletion not permitted. |
| Own allergies | ✅ | ✅ | ✅ | ✅ (soft) | — |
| Own conditions | ✅ | ✅ | ✅ | ✅ (soft) | — |
| Own medications | ✅ | ✅ | ✅ | ✅ (soft) | — |
| Own health records | ✅ | ✅ | ❌ NEVER | ❌ NEVER | Records are immutable; new version must be appended. |
| Own record versions | ❌ | ✅ | ❌ NEVER | ❌ NEVER | — |
| Own consents | ✅ (grant) | ✅ | ✅ (revoke) | ❌ NEVER | Consent history is permanent audit trail. |
| Own emergency token | ❌ | ✅ | ✅ (regenerate) | ❌ NEVER | Regeneration revokes old token. |
| Own audit log | ❌ | ✅ | ❌ NEVER | ❌ NEVER | — |
| Another patient's profile or records | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |
| Doctor profiles | ❌ | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |
| Admin functions | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |

#### DOCTOR permissions

| Resource | Create | Read | Update | Delete | Notes |
|----------|--------|------|--------|--------|-------|
| Own user account | ✅ | ✅ | ✅ | ✅ (soft) | — |
| Own doctor profile | ✅ | ✅ | ✅ | ❌ NEVER | Verification status set by ADMIN only. |
| Patient profile (name + WHRM ID) | ❌ | ✅ (lookup only) | ❌ NEVER | ❌ NEVER | No medical data visible without consent. |
| Patient medical records | ❌ | ✅ only with ACTIVE consent | ❌ NEVER | ❌ NEVER | Scope enforced server-side. |
| Health records (new entry) | ✅ only with ACTIVE consent | ❌ | ❌ NEVER | ❌ NEVER | Author recorded; record immutable after creation. |
| Consent requests | ✅ (request) | ✅ (own requests) | ❌ NEVER | ❌ NEVER | Doctor initiates; patient decides. |
| Another doctor's profile or data | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |
| Audit log | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |
| Admin functions | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | — |
| Unverified doctors: patient lookup | ❌ NEVER | ❌ NEVER | ❌ NEVER | ❌ NEVER | Lookup blocked until admin-verified. |

#### ADMIN permissions

| Resource | Create | Read | Update | Delete | Notes |
|----------|--------|------|--------|--------|-------|
| All user accounts | ❌ | ✅ | ✅ (status/role) | ✅ (soft) | Cannot read password hashes. |
| Doctor verification status | ❌ | ✅ | ✅ (approve/reject) | ❌ | — |
| All audit logs | ❌ | ✅ | ❌ NEVER | ❌ NEVER | Audit log is append-only; nobody deletes it. |
| All emergency access events | ❌ | ✅ | ✅ (mark reviewed) | ❌ NEVER | — |
| All consents | ❌ | ✅ | ❌ NEVER | ❌ NEVER | Admin cannot grant or revoke consent on behalf of users. |
| All health records | ❌ | ✅ (for audit/support) | ❌ NEVER | ❌ NEVER | Access itself is audit-logged. |
| System reports | ❌ | ✅ | ❌ | ❌ | — |
| Patient profile | ❌ | ✅ | ❌ NEVER | ❌ NEVER | Admin NEVER modifies medical data. |

---

## 3. Functional Requirements

### 3.1 Authentication

- FR-AUTH-001: The system shall allow any visitor to register with an email address and password.
- FR-AUTH-002: The system shall enforce a password policy: minimum 12 characters, at least one uppercase letter, one lowercase letter, one digit, and one special character.
- FR-AUTH-003: The system shall hash all passwords with Argon2id (preferred) or BCrypt cost 12 (fallback); plaintext passwords shall never be stored or logged.
- FR-AUTH-004: The system shall send an email verification link on registration; unverified accounts may not log in.
- FR-AUTH-005: The system shall issue a JWT access token (15-minute TTL) and a rotating refresh token (7-day TTL) on successful login.
- FR-AUTH-006: The system shall store refresh tokens as hashed values in the `refresh_tokens` table and transmit them only via httpOnly, Secure, SameSite=Strict cookies.
- FR-AUTH-007: On refresh-token reuse detection the system shall immediately revoke the entire token family and require the user to log in again.
- FR-AUTH-008: The system shall lock an account for 15 minutes after 5 consecutive failed login attempts.
- FR-AUTH-009: The system shall provide password-reset via a time-limited email link (1-hour TTL).
- FR-AUTH-010: The system shall provide a logout endpoint that revokes the current refresh-token family.
- FR-AUTH-011: The system shall assign one of three roles to every account: PATIENT, DOCTOR, or ADMIN.
- FR-AUTH-012: The system shall enforce roles at the method level on every protected endpoint.

### 3.2 Patient Profile & WHRM ID

- FR-PAT-001: The system shall create exactly one patient profile per PATIENT account.
- FR-PAT-002: The system shall assign a globally unique, human-readable WHRM ID in the format `WHRM-YYYY-NNNNNN` (year of registration, zero-padded sequential number) at profile creation; this ID is immutable.
- FR-PAT-003: The system shall allow the patient to update demographic fields: name, date of birth, blood group, gender, address, emergency contact name and phone, insurer name and policy number.
- FR-PAT-004: The system shall allow the patient to view their own full profile at any time.
- FR-PAT-005: The system shall not allow the patient to delete their profile.

### 3.3 Medical Data & Records

- FR-REC-001: The system shall allow patients and authorised doctors to create allergy entries (substance, reaction, severity).
- FR-REC-002: The system shall allow patients and authorised doctors to create chronic condition entries (name, ICD code, diagnosis date, notes).
- FR-REC-003: The system shall allow patients and authorised doctors to create medication entries (name, dosage, frequency, start date, end date, prescribing doctor).
- FR-REC-004: The system shall allow patients and authorised doctors to create health records with a type (report, prescription, visit_note, vaccination), title, date, notes, and optional file attachment.
- FR-REC-005: The system shall never overwrite a health record; every update must create a new version row in `record_versions`.
- FR-REC-006: The system shall allow patients to view the full version history of any of their records.
- FR-REC-007: The system shall accept file attachments of type PDF, JPEG, and PNG only, with a maximum size of 10 MB.
- FR-REC-008: The system shall store uploaded files under a random (non-guessable) filename via the `StorageService` interface.
- FR-REC-009: The system shall pass every uploaded file through a virus-scan hook interface before persisting it; infected files shall be rejected.
- FR-REC-010: Every access to a health record (read or write) shall be recorded in the audit log.

### 3.4 Consent

- FR-CON-001: A verified doctor shall be able to send a consent request to a patient, specifying scope (full record or a list of record types) and requested duration (24 h, 7 d, 30 d, or a custom date).
- FR-CON-002: A patient shall see all pending consent requests on their dashboard and approve or reject each one.
- FR-CON-003: On approval the system shall create a consent row in state `active` with the agreed scope and expiry.
- FR-CON-004: The consent state machine shall enforce: `pending` → `active` on patient approval; `pending` → `rejected` on patient rejection; `active` → `revoked` on patient revocation; `active` → `expired` automatically when the expiry timestamp passes.
- FR-CON-005: Every doctor request for patient data shall be checked server-side against the consent table; no consent or expired/revoked consent shall result in HTTP 403.
- FR-CON-006: A patient shall be able to revoke any active consent at any time.
- FR-CON-007: Consent history shall be permanent and append-only in the audit trail.
- FR-CON-008: The system shall notify the patient by email when a doctor submits a consent request.

### 3.5 Emergency Access

- FR-EMR-001: The system shall generate an opaque random emergency token for each patient at profile creation and store only its hash.
- FR-EMR-002: The patient shall be able to regenerate their emergency token at any time; regeneration immediately revokes the previous token.
- FR-EMR-003: The system shall provide a QR-card endpoint that returns a PNG QR code encoding the URL `{base_url}/emergency/{token}`.
- FR-EMR-004: The public emergency endpoint `GET /api/v1/emergency/{token}` shall require no authentication and return only: patient name, age, blood group, allergies, chronic conditions, current critical medications, and emergency contact.
- FR-EMR-005: Every access to the public emergency endpoint shall be logged to `emergency_access_events`.
- FR-EMR-006: On every emergency access the system shall queue outbox notifications to all emergency contacts and the insurer.
- FR-EMR-007: A verified doctor shall be able to invoke a break-glass access `POST /api/v1/emergency/break-glass` with a mandatory `reason`; this grants time-limited (2-hour) full record access, alerts the patient and emergency contacts, and creates a flagged audit entry for admin review.
- FR-EMR-008: If more than 10 scans of the same token occur within any 60-minute rolling window, the system shall create an anomaly-flag entry in the audit log and generate an admin alert.
- FR-EMR-009: The public emergency endpoint shall be rate-limited to 20 requests per minute per IP.

### 3.6 Audit

- FR-AUD-001: The `audit_log` table shall be append-only; the application database user shall have no UPDATE or DELETE privilege on it.
- FR-AUD-002: The system shall log every login attempt (success/failure), every record access (read/write), every consent change, every emergency access event, every file upload/download, and every admin action.
- FR-AUD-003: Each audit entry shall record: timestamp, event type, actor user ID, target resource type and ID, outcome, IP address, and correlation ID.
- FR-AUD-004: Patients shall be able to retrieve a paginated list of their own audit log entries.
- FR-AUD-005: Admins shall be able to retrieve a paginated, date-range-filtered audit log across all users.
- FR-AUD-006: Audit log entries shall be retained for a minimum of 7 years.

### 3.7 Notifications

- FR-NOT-001: The system shall send email notifications for: account registration, email verification, password reset, consent request, consent approval/rejection, consent revocation, emergency access, break-glass access.
- FR-NOT-002: All outbound emails shall be dispatched through the outbox pattern (`outbox_notifications` table + scheduled worker) to guarantee delivery under transient failures.
- FR-NOT-003: The outbox worker shall retry failed sends up to 5 times with exponential back-off (1 min, 2 min, 4 min, 8 min, 16 min).
- FR-NOT-004: The `NotificationChannel` interface shall abstract the transport layer so SMS or push can be added without changing business logic.
- FR-NOT-005: In development the system shall use Mailpit (local SMTP trap) so no real emails are sent.

### 3.8 Dashboards

- FR-DASH-001: The patient dashboard shall display: health summary card, recent records list, active consents with revoke action, pending access requests, emergency access history, and a QR card with download (PNG and PDF).
- FR-DASH-002: The doctor dashboard shall display: patients with active consent, pending consent requests, recently viewed patients, WHRM ID search, and an add-record form.
- FR-DASH-003: The admin dashboard shall display: doctor verification queue with approve/reject actions, user counts, emergency events with mark-reviewed action, audit-log search, and a system health widget backed by Actuator `/health`.
- FR-DASH-004: All dashboard pages shall display meaningful loading states, empty states, and human-readable error messages.
- FR-DASH-005: All dashboard pages shall be responsive and keyboard-accessible.

### 3.9 Reports

- FR-RPT-001: A patient shall be able to download a PDF health summary containing their profile, conditions, allergies, medications, and the 10 most recent records.
- FR-RPT-002: A patient shall be able to export their full data as a CSV file.
- FR-RPT-003: An admin shall be able to download CSV and PDF reports for emergency accesses and audit events, filtered by date range.
- FR-RPT-004: All reports shall be generated server-side and streamed as file downloads with the correct `Content-Type` header.

### 3.10 Admin

- FR-ADM-001: An admin shall be able to list all unverified doctor accounts and approve or reject each one.
- FR-ADM-002: An admin shall be able to soft-delete any user account; soft-deleted accounts cannot log in.
- FR-ADM-003: An admin shall be able to search the audit log by user, event type, and date range.
- FR-ADM-004: An admin shall be able to view and mark-reviewed all emergency access events.
- FR-ADM-005: An admin shall be able to view system health via the Actuator `/health` endpoint.

---

## 4. Non-Functional Requirements

### 4.1 Security

- NFR-SEC-001: All endpoints shall be protected against the OWASP ASVS Level 2 controls relevant to a web API (injection, broken auth, sensitive data exposure, broken access control, security misconfiguration).
- NFR-SEC-002: Sensitive personal fields (national ID if stored, insurer policy number, emergency contact phone) shall be encrypted at rest using AES-256-GCM; the encryption key shall be read from an environment variable and never committed.
- NFR-SEC-003: Passwords shall be hashed with Argon2id (memory 64 MB, iterations 3, parallelism 1) or BCrypt cost 12; no other hash algorithm is permitted.
- NFR-SEC-004: JWT access tokens shall have a 15-minute TTL; refresh tokens a 7-day TTL with rotation and reuse detection.
- NFR-SEC-005: Refresh tokens shall be transmitted only via httpOnly, Secure, SameSite=Strict cookies; never in a response body.
- NFR-SEC-006: Rate limiting shall be applied with Bucket4j to: login (5 req/min), registration (3 req/min), password-reset request (3 req/min), and the public emergency endpoint (20 req/min per IP).
- NFR-SEC-007: CORS shall allow only origins listed in `CORS_ALLOWED_ORIGINS` (env var); no wildcard in production.
- NFR-SEC-008: The following HTTP security headers shall be set on every response: `Content-Security-Policy`, `Strict-Transport-Security` (HSTS, `max-age=31536000; includeSubDomains`), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`.
- NFR-SEC-009: No stack traces or internal exception details shall be returned to clients; RFC 7807 problem-details format only.
- NFR-SEC-010: All secrets (DB credentials, JWT signing key, encryption key, SMTP credentials) shall come from environment variables; they shall never appear in source code or logs.
- NFR-SEC-011: Parameterised queries (JPA/JPQL or Spring Data) shall be used everywhere; no string-concatenated SQL.
- NFR-SEC-012: Sensitive data (passwords, tokens, PII) shall never be written to logs.

### 4.2 Scalability

- NFR-SCA-001: The backend shall follow 12-factor app principles: config from env, stateless processes, explicit port binding.
- NFR-SCA-002: All list endpoints shall be paginated; cursor-based pagination is preferred for large time-ordered sets (audit log, emergency events), page-based pagination is acceptable for bounded sets.
- NFR-SCA-003: Repository queries shall be written to avoid N+1 fetches; use `JOIN FETCH` or batch loading where collections are needed.
- NFR-SCA-004: A database connection pool (HikariCP) shall be configured with explicit min/max pool sizes from environment variables.
- NFR-SCA-005: Request body size shall be limited to 10 MB.

### 4.3 Accessibility

- NFR-ACC-001: The frontend shall conform to WCAG 2.1 Level AA: minimum 4.5:1 contrast ratio for body text, 3:1 for large text.
- NFR-ACC-002: All interactive elements shall be reachable and operable by keyboard alone.
- NFR-ACC-003: All form inputs shall have associated `<label>` elements; all images shall have descriptive `alt` text.
- NFR-ACC-004: The layout shall be responsive down to 375 px viewport width.

### 4.4 Compliance Notes (DPDP Act 2023)

- NFR-COM-001: The system is designed following the data-minimisation principle of the Digital Personal Data Protection Act 2023; only data necessary for the stated purpose is collected.
- NFR-COM-002: Consent is explicit, purpose-specific, and time-bound; every consent grant and revocation is recorded.
- NFR-COM-003: The audit log provides a complete record of data access, supporting the right of the data principal to know who accessed their data.
- NFR-COM-004: The patient data export (CSV) supports the right of data portability.
- NFR-COM-005: Soft delete supports the right to erasure workflow; full hard-delete capability is a future compliance item.
- NFR-COM-006: Audit log retention of 7 years aligns with anticipated record-keeping obligations.
- NFR-COM-007: No data shall be transferred outside India without explicit consent (the current implementation uses local/regional infrastructure only).

---

## 5. Out of Scope

The following items are explicitly out of scope for the initial implementation. They are designed for in the architecture to allow later addition without rewrites.

| Item | Design provision |
|------|-----------------|
| Aadhaar / APAAR linking | `IdentityProvider` interface exists; Aadhaar adapter is a future implementation. |
| Mobile OTP login | `IdentityProvider` interface covers OTP; channel not wired. |
| Face ID / biometric login | `IdentityProvider` interface covers biometric; not implemented. |
| Redis caching | Service layer is stateless; cache can be added without logic changes. |
| Read replicas | Repository layer accepts a `DataSource`; routing datasource can be injected. |
| Message queue (Kafka/RabbitMQ) | Outbox pattern decouples dispatch; a queue consumer replaces the scheduler worker. |
| SMS notifications | `NotificationChannel` interface exists; SMS adapter is a future implementation. |
| Production S3 / object storage | `StorageService` interface exists; S3 adapter replaces the local impl. |
