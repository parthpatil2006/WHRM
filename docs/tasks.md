# WHRM — World Health Record Management
## Implementation Task Checklist

Each task is atomic: after completing it the project must compile and all existing tests must pass. Work through phases in order. Do not start a phase until the previous phase is fully green.

---

## Phase 1 — Skeleton

- [ ] **1.1** Initialise a Spring Boot 3 / Java 21 project using Spring Initializr or the Maven archetype. Use Gradle (Kotlin DSL preferred) or Maven. Add all dependencies: Spring Web, Spring Security, Spring Data JPA, Spring Validation, Spring Actuator, Spring Mail, Spring Scheduler, Flyway, PostgreSQL driver, Lombok, MapStruct, Bucket4j, Argon2 (Bouncy Castle), jjwt (or nimbus-jose-jwt), OpenPDF, ZXing (QR code), Testcontainers (test scope), JUnit 5, Mockito.
- [ ] **1.2** Initialise a React 18 + TypeScript + Vite frontend project in `frontend/`. Add dependencies: React Router v6, TanStack Query v5, React Hook Form, Zod, Tailwind CSS (or CSS Modules), Vitest, React Testing Library, Playwright.
- [ ] **1.3** Write `docker-compose.yml` at the repo root with four services: `api` (Spring Boot, port 8080), `web` (nginx serving the Vite build, port 3000, proxies `/api` to `api:8080`), `postgres` (PostgreSQL 16, port 5432), `mailpit` (port 1025 SMTP + 8025 UI). Include a `volumes` section for postgres data persistence and a `.env` file reference.
- [ ] **1.4** Create `.env.example` at the repo root listing every environment variable from `design.md` section 11.2 with placeholder values and a one-line comment describing each variable. No real secrets.
- [ ] **1.5** Write the Flyway baseline migration `V1__create_all_tables.sql` creating all 14 tables from `design.md` section 2 exactly as specified: column names, types, nullability, defaults, primary keys, foreign keys, and UNIQUE constraints.
- [ ] **1.6** Write the Flyway migration `V2__add_indexes.sql` adding all indexes specified in the data model (every FK column, `users.email`, `users.role`, `patient_profiles.whrm_id`, `refresh_tokens.token_hash`, `refresh_tokens.family_id`, `audit_log.created_at`, `outbox_notifications.status`, `emergency_tokens.token_hash` partial index, and all others listed in section 2).
- [ ] **1.7** Write the Flyway migration `V3__audit_log_revoke_dml.sql` that revokes UPDATE and DELETE privileges on `audit_log` from the application DB user (`whrm_app_user`). Ensure `docker-compose.yml` creates this role with appropriate grants.
- [ ] **1.8** Configure Spring Boot Actuator: expose `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` endpoints. Set `management.endpoints.web.exposure.include=health`. Health endpoint returns `{ status: "UP" }` with liveness and readiness sub-components.
- [ ] **1.9** Configure structured JSON logging using Logback with `logstash-logback-encoder`. Every log line must be a valid JSON object including `timestamp`, `level`, `logger`, `message`, `correlationId` (from MDC), and `traceId`.
- [ ] **1.10** Write a `CorrelationIdFilter` (servlet filter) that reads `X-Correlation-ID` from the request header or generates a UUID if absent, writes it to MDC key `correlationId`, and adds it to every response header.
- [ ] **1.11** Write the GitHub Actions workflow file `.github/workflows/ci.yml` with the pipeline described in `design.md` section 11.3: checkout, JDK 21, Maven/Gradle cache, Checkstyle lint, backend build, backend test, Node 20, npm cache, ESLint + TS type-check, Vitest, Vite build. Triggered on push and pull_request to `main`.
- [ ] **1.12** Write a database seed script `scripts/seed.sql` (or a Spring `ApplicationRunner` bean active on the `seed` profile) that creates four demo accounts: one PATIENT (email `patient@demo.whrm`, password `Demo@Patient123`), one unverified DOCTOR (`doctor.unverified@demo.whrm`, `Demo@Doctor123`), one verified DOCTOR (`doctor.verified@demo.whrm`, `Demo@Doctor123`), one ADMIN (`admin@demo.whrm`, `Demo@Admin123`). Hash all passwords before inserting.

---

## Phase 2 — Auth

- [ ] **2.1** Create the `users` JPA entity mapping the `users` table. Add a Spring Data repository with methods: `findByEmail`, `findByEmailVerificationToken`. Annotate with `@SoftDelete` or implement `deleted_at` filtering via `@Where` (Hibernate) or query methods.
- [ ] **2.2** Create `RegisterRequestDto` (email, password, role) with Bean Validation annotations: `@Email`, `@NotBlank`, `@Size(min=12)`, custom `@StrongPassword` annotation enforcing the password policy. Create `UserDto` (id, email, role, emailVerified) as the response type.
- [ ] **2.3** Implement `POST /api/v1/auth/register`: validate request, check duplicate email (return `409`), hash password with Argon2id (`BouncyCastleArgon2PasswordEncoder`) or BCrypt-12 (`BCryptPasswordEncoder`), save user, generate and store hashed email verification token, send verification email via outbox, return `201 UserDto`.
- [ ] **2.4** Implement `POST /api/v1/auth/verify-email`: look up hashed token, check not expired, set `email_verified = true`, clear token fields, return `200`.
- [ ] **2.5** Configure Spring Security: permit `/api/v1/auth/**` and `/api/v1/emergency/**` and `/actuator/health/**`; require authentication on all other endpoints. Create a `JwtAuthenticationFilter` that extracts the Bearer token, validates it (signature, expiry), and sets the `SecurityContext`.
- [ ] **2.6** Implement `POST /api/v1/auth/login`: look up user by email, check email verified (403 if not), check lockout (403 if locked), verify password hash, reset `failed_login_attempts`, issue JWT access token (15m, RS256 or HS256 from env), issue refresh token (UUID, store hashed with `family_id`), set httpOnly Secure SameSite=Strict cookie, return `200 { accessToken, user }`. On bad credentials: increment `failed_login_attempts`; if reaches 5 set `locked_until = now() + 15m`. Never reveal which field was wrong.
- [ ] **2.7** Implement `POST /api/v1/auth/refresh`: read cookie, hash it, look up in `refresh_tokens`, check revoked/expired. On valid: revoke current row, issue new token (same `family_id`), set new cookie, return new access token. On reuse: revoke entire family, return `401`.
- [ ] **2.8** Implement `POST /api/v1/auth/logout`: read cookie, look up family, revoke all rows in that family, clear the cookie, return `204`.
- [ ] **2.9** Implement `POST /api/v1/auth/password-reset/request`: look up user by email, generate and store hashed reset token (1-hour TTL), queue email via outbox, return `200` regardless of whether the email exists (no enumeration). Implement `POST /api/v1/auth/password-reset/confirm`: validate token (not expired), hash new password, save, invalidate token, revoke all refresh families for the user, return `200`.
- [ ] **2.10** Add method-level security: annotate service or controller methods with `@PreAuthorize("hasRole('PATIENT')")`, `@PreAuthorize("hasRole('DOCTOR')")`, `@PreAuthorize("hasRole('ADMIN')")` as appropriate. Enable `@EnableMethodSecurity` in the security config.
- [ ] **2.11** Add Bucket4j rate limiting as a servlet filter or Spring MVC `HandlerInterceptor`. Apply limits as specified in `design.md` section 4.5. Return `429` with `Retry-After` header when exceeded.
- [ ] **2.12** Write a `GlobalExceptionHandler` (`@RestControllerAdvice`) that maps every exception to RFC 7807 problem-details. Ensure no stack traces appear in responses. Map: `ConstraintViolationException` → 422, `AccessDeniedException` → 403, `AuthenticationException` → 401, all unhandled → 500 with generic message.
- [ ] **2.13** Write tests (JUnit 5 + Testcontainers with real PostgreSQL):
  - Register with valid data → 201; register with duplicate email → 409; register with weak password → 422.
  - Login with correct credentials → 200 + access token + cookie; with wrong password → 401; after 5 failures → 403 locked.
  - Refresh with valid cookie → 200 + new token; reuse old cookie → 401 + family revoked.
  - Access protected endpoint with valid token → 200; with no token → 401; with PATIENT token on DOCTOR endpoint → 403.
  - Rate limit: 6th login attempt from same IP within 1 minute → 429.

---

## Phase 3 — Patient Profile & Records

- [ ] **3.1** Create `patient_profiles` JPA entity. Implement `EncryptionService` (AES-256-GCM) and annotate the five encrypted fields with a `@Convert` JPA attribute converter that calls `EncryptionService` on read/write. The key comes from `FIELD_ENCRYPTION_KEY` env var.
- [ ] **3.2** Implement the WHRM ID generator: a Spring bean that atomically increments a per-year counter (use a PostgreSQL sequence named `whrm_id_seq_{year}`, created by a Flyway migration, or use a `SELECT MAX + 1` with a row lock) and formats the result as `WHRM-YYYY-NNNNNN`.
- [ ] **3.3** Implement `POST /api/v1/patients/me/profile` (create profile, generate WHRM ID, generate emergency token, return `201 PatientProfileDto`), `GET /api/v1/patients/me/profile` (return own profile), `PUT /api/v1/patients/me/profile` (update mutable fields). Ensure a second POST returns `409`.
- [ ] **3.4** Implement `GET /api/v1/patients/lookup/{whrmId}` (DOCTOR only, verified only): return `{ whrmId, fullName }`. No medical data.
- [ ] **3.5** Create JPA entities and repositories for `allergies`, `conditions`, `medications`. Implement full CRUD endpoints for each under `/api/v1/patients/me/allergies`, `/conditions`, `/medications`. Soft-delete on DELETE. Enforce ownership: a patient can only access their own rows.
- [ ] **3.6** Create `health_records` and `record_versions` JPA entities. Implement `POST /api/v1/patients/me/records` (create record + version 1 snapshot in `record_versions`). On subsequent updates (if any update endpoint is added later), always append a new `record_versions` row; never modify the previous one.
- [ ] **3.7** Implement `StorageService` interface and `LocalStorageService` implementation. Add a `VirusScanService` interface and `NoopVirusScanService` default. Integrate into the record-creation flow: validate MIME type (PDF/JPEG/PNG), validate size (≤10 MB), call `virusScanService.scan()`, call `storageService.store()`, persist `file_reference` and `file_original_name`.
- [ ] **3.8** Implement `GET /api/v1/patients/me/records` (paginated, page-based), `GET /api/v1/patients/me/records/{id}`, `GET /api/v1/patients/me/records/{id}/versions`, `GET /api/v1/patients/me/records/{id}/file` (streams bytes, sets `Content-Disposition: attachment; filename="..."`).
- [ ] **3.9** Write tests:
  - Create profile → WHRM ID assigned, format correct; second create → 409.
  - Allergy CRUD: create, read, update, soft-delete; deleted row not returned in list.
  - Create health record with PDF file → 201, file stored; with invalid MIME → 400; with 11 MB file → 413.
  - Version history: create record, fetch versions → version 1 present.
  - Ownership: PATIENT B cannot GET PATIENT A's records → 403.

---

## Phase 4 — Doctor & Consent

- [ ] **4.1** Create `doctor_profiles` JPA entity and repository. On DOCTOR registration (Phase 2.3), after user creation, automatically create a `doctor_profiles` row with `verified = false`. Implement `GET /api/v1/admin/doctors/unverified`, `POST /api/v1/admin/doctors/{id}/approve`, `POST /api/v1/admin/doctors/{id}/reject`.
- [ ] **4.2** Add a `DoctorVerificationGuard` check to any endpoint that requires a verified doctor: throw `403` if `doctor_profiles.verified = false`. Apply to patient lookup and all consent/record endpoints accessed by DOCTORs.
- [ ] **4.3** Create `consents` JPA entity and repository. Implement `POST /api/v1/consent/request` (DOCTOR, verified): validate patient exists (by WHRM ID in body), create consent row in `PENDING` state, queue email notification to patient.
- [ ] **4.4** Implement `GET /api/v1/consent/patient/pending` and `/active`, `POST /api/v1/consent/{id}/approve`, `POST /api/v1/consent/{id}/reject`, `POST /api/v1/consent/{id}/revoke`. Enforce that only the patient who owns the consent can call approve/reject/revoke.
- [ ] **4.5** Implement `ConsentGuard.requireActiveConsent(doctorUserId, patientId, recordType)`: called by all doctor record-access service methods. Throws `ConsentViolationException` (→ 403) if no active, non-expired consent of the right scope exists.
- [ ] **4.6** Implement a scheduled task (`@Scheduled(fixedRate = 60000)`) that sets `status = EXPIRED` on all consents where `status = ACTIVE AND expires_at < now()`. Log each expiry to `audit_log`.
- [ ] **4.7** Add doctor-specific record endpoints: `GET /api/v1/patients/{patientId}/records` and `POST /api/v1/patients/{patientId}/records`. Both call `ConsentGuard.requireActiveConsent()` before proceeding. The POST sets `author_user_id` to the doctor's user ID.
- [ ] **4.8** Implement `GET /api/v1/consent/doctor/my-requests`: doctor sees their own consent requests (all statuses).
- [ ] **4.9** Write tests:
  - Doctor (unverified) cannot look up patient → 403; after admin approval → 200.
  - Full consent flow: doctor requests → patient approves → doctor reads patient record → 200; doctor reads after patient revokes → 403.
  - Consent expires: insert consent with `expires_at = now() - 1s`, trigger expiry check, attempt access → 403.
  - Doctor cannot access another patient's records even with consent to a different patient.
  - Admin approve/reject endpoints: only ADMIN role succeeds.

---

## Phase 5 — Audit Log

- [ ] **5.1** Create `audit_log` JPA entity (no `updated_at` column) and repository with only `save()` and `findBy*` methods. Annotate the entity `@Immutable` (Hibernate). Confirm that the Flyway `V3` migration has revoked UPDATE/DELETE from `whrm_app_user`.
- [ ] **5.2** Create an `AuditService` with a single method `log(AuditEvent event)`. Call it from: auth service (login attempt, lockout, password reset), record service (every read and write), consent service (request, grant, reject, revoke, expire), emergency service (access, break-glass), admin service (approve/reject doctor, delete user).
- [ ] **5.3** Implement `GET /api/v1/patients/me/audit` (PATIENT, cursor-paged, `limit` max 100): returns only entries where `actor_user_id = current patient's user id OR target_resource_id` belongs to their patient profile. Never leaks other patients' entries.
- [ ] **5.4** Implement `GET /api/v1/admin/audit` (ADMIN, cursor-paged, filters: `userId`, `eventType`, `from`, `to`).
- [ ] **5.5** Write tests:
  - Perform a login → audit entry created with correct `event_type`, `actor_user_id`, `outcome`.
  - Attempt `UPDATE audit_log SET outcome = 'CHANGED' WHERE id = ?` via JDBC with the app DB user → expect `PSQLException` permission denied.
  - Patient audit endpoint: patient A cannot see patient B's log entries.
  - Admin audit endpoint: filters by date range return only entries within range.

---

## Phase 6 — QR Card & Emergency

- [ ] **6.1** Create `emergency_tokens` JPA entity and repository. Add `EmergencyTokenService.generateToken(patientId)`: generate 32-byte `SecureRandom` token, store SHA-256 hash, return plaintext token. Call this from patient profile creation (Phase 3.3).
- [ ] **6.2** Implement `GET /api/v1/patients/me/emergency-token` (PATIENT): returns current plaintext token only if regenerated in this same request; otherwise returns a masked indicator that a token exists. Implement `POST /api/v1/patients/me/emergency-token/regenerate` (PATIENT): revoke current token, generate new one, return new plaintext token.
- [ ] **6.3** Implement `GET /api/v1/patients/me/qr-card` (PATIENT): generate a QR code PNG encoding `{APP_BASE_URL}/emergency/{token}` using ZXing (`QRCodeWriter`). Return `Content-Type: image/png`. Do not expose the token in any JSON response after generation.
- [ ] **6.4** Create `emergency_access_events` JPA entity and repository.
- [ ] **6.5** Implement `GET /api/v1/emergency/{token}` (public, no auth): hash the path token, look up `emergency_tokens` where hash matches and `revoked = false` (return `404` if not found). Load patient data. Build `EmergencyViewDto` with ONLY: `fullName`, `age` (derived from DOB), `bloodGroup`, `allergies` (name + reaction), `chronicConditions` (name only), `criticalMedications` (name + dosage + frequency where end_date is null), `emergencyContactName`, `emergencyContactPhone`. Log to `emergency_access_events`. Queue outbox notifications to emergency contacts and insurer. Return `200 EmergencyViewDto`. Rate-limit: 20/min per IP.
- [ ] **6.6** Implement `POST /api/v1/emergency/break-glass` (DOCTOR, verified): validate `whrmId` and `reason` present, look up patient, create `emergency_access_events` row (`BREAK_GLASS`), insert a synthetic consent with `scope = FULL`, `expires_at = now() + 2h`, `status = ACTIVE`, queue notifications, return `201 BreakGlassResponseDto { patientName, whrmId, accessExpiresAt }`.
- [ ] **6.7** Implement anomaly detection: a `@Scheduled(fixedRate = 300000)` task (every 5 min) queries `emergency_access_events` grouped by `token_id` for counts in the past 60 minutes. For any token with count > 10, insert an `audit_log` entry (`event_type = EMERGENCY_ANOMALY`) and queue an admin-alert email. Guard against double-flagging (track last flagged timestamp per token).
- [ ] **6.8** Write tests:
  - Token lifecycle: generate, validate, revoke, regenerate; revoked token returns 404 on public endpoint.
  - Public endpoint returns exactly the allowed fields (no WHRM ID, no insurer, no dates).
  - Public endpoint with valid token → `emergency_access_events` row created → outbox notification queued.
  - Break-glass: creates event, creates 2h consent, notifications queued; doctor can read patient records until expiry.
  - Anomaly detection: insert 11 events within 60 min for one token → audit log anomaly entry created.
  - Rate limit: 21st request from same IP → 429.

---

## Phase 7 — Dashboards

- [ ] **7.1** Build the **Patient Dashboard** (`/dashboard`):
  - `HealthSummaryCard`: shows blood group, count of active conditions, count of active medications.
  - `RecentRecordsList`: last 5 health records with type badge, title, date; click navigates to `/dashboard/records/:id`.
  - `ActiveConsentsList`: table of active consents (doctor name, scope, expires at) with a Revoke button per row; calls `POST /api/v1/consent/{id}/revoke`, invalidates query on success.
  - `PendingRequestsList`: pending consent requests with Approve and Reject buttons per row.
  - `EmergencyAccessHistory`: last 10 emergency access events (timestamp, type, IP).
  - `QrCardSection`: displays the QR card image, Download PNG button, Download PDF button.
- [ ] **7.2** Build the **Doctor Dashboard** (`/doctor`):
  - `ActiveConsentPatients`: list of patients with active consent (name, WHRM ID, expiry, View Records link).
  - `PendingRequestsSent`: list of consent requests the doctor has sent with status badges.
  - `RequestConsentForm`: input for WHRM ID, scope selector (FULL / SELECTIVE with record type checkboxes), duration selector; submits `POST /api/v1/consent/request`.
  - `RecentlyViewed`: last 5 patients viewed (from TanStack Query cache; not persisted server-side).
  - `WhrmIdSearchBar`: searches `GET /api/v1/patients/lookup/{whrmId}` and navigates to patient detail on success.
  - `AddRecordForm`: on `/doctor/patients/:patientId`, shown only when consent is active; uploads to `POST /api/v1/patients/{patientId}/records`.
- [ ] **7.3** Build the **Admin Dashboard** (`/admin`):
  - `DoctorVerificationQueue`: table of unverified doctors (name, registration number, registered at) with Approve and Reject buttons; calls admin endpoints, invalidates list query.
  - `SummaryCards`: four cards showing total users, total patients, total doctors verified, emergency events today (read from API).
  - `EmergencyEventsTable`: cursor-paginated table of emergency events, unreviewed highlighted, Mark Reviewed button per row.
  - `AuditSearch`: filter form (userId, eventType, from, to date pickers), results in a cursor-paginated table.
  - `SystemHealthWidget`: polls `GET /actuator/health` every 30 seconds, shows UP/DOWN badge and sub-component status.
- [ ] **7.4** Add loading states (skeleton loaders), empty states (descriptive message + action link), and error states (human-readable message, retry button) to every list and card component.
- [ ] **7.5** Ensure all three dashboards pass basic keyboard navigation: tab order is logical, all interactive elements are reachable via keyboard, all modals trap focus and can be dismissed with Escape.
- [ ] **7.6** Write Vitest + React Testing Library tests for each dashboard (happy path at minimum):
  - Patient dashboard: mock API responses, render component, assert health summary values displayed, assert consent list shows revoke button, assert QR section present.
  - Doctor dashboard: mock lookup response, assert patient name shown; mock consent list, assert request form present.
  - Admin dashboard: mock unverified doctor list, assert approve/reject buttons; mock health API, assert UP badge.

---

## Phase 8 — Reports

- [ ] **8.1** Add OpenPDF (`com.github.librepdf:openpdf`) dependency. Implement `PatientPdfReportService.generateHealthSummary(patientId)`: builds a clean printable PDF containing: patient name, WHRM ID, DOB, blood group, emergency contact; active conditions table; active allergies table; active medications table; last 10 health records list (title, type, date, notes). Returns `byte[]`.
- [ ] **8.2** Implement `GET /api/v1/patients/me/report/pdf` (PATIENT): call `PatientPdfReportService`, stream result with `Content-Type: application/pdf` and `Content-Disposition: attachment; filename="whrm-report-{whrmId}.pdf"`.
- [ ] **8.3** Implement `GET /api/v1/patients/me/export/csv` (PATIENT): generate a multi-section CSV (profile row, then conditions, allergies, medications, records each with a header row). Stream with `Content-Type: text/csv` and `Content-Disposition: attachment; filename="whrm-export-{whrmId}.csv"`.
- [ ] **8.4** Implement `GET /api/v1/admin/reports/emergency?from=&to=&format=csv|pdf` (ADMIN): generate emergency-access-events report filtered by date range. CSV lists all columns of `emergency_access_events`; PDF renders a summary table with totals.
- [ ] **8.5** Implement `GET /api/v1/admin/reports/audit?from=&to=&format=csv|pdf` (ADMIN): generate audit log report filtered by date range.
- [ ] **8.6** Write tests:
  - Patient PDF endpoint → 200, `Content-Type: application/pdf`, body length > 0.
  - Patient CSV endpoint → 200, `Content-Type: text/csv`, first line matches expected header.
  - Admin emergency PDF report → 200, non-empty body.
  - Admin audit CSV report with date range → 200, CSV contains only entries within the range.

---

## Phase 9 — Hardening & README

- [ ] **9.1** Add a `SecurityHeadersFilter` (servlet filter, highest precedence) that sets on every response: `Content-Security-Policy: default-src 'self'`, `Strict-Transport-Security: max-age=31536000; includeSubDomains`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`.
- [ ] **9.2** Set `spring.servlet.multipart.max-file-size=10MB` and `spring.servlet.multipart.max-request-size=10MB`. Add a `ContentCachingRequestWrapper` size-limit filter for non-multipart requests (reject > 10 MB with `413`).
- [ ] **9.3** Audit every endpoint: confirm that every request DTO has `@Valid` annotation on the controller parameter, and that every field has a constraint annotation. Confirm the global exception handler maps `MethodArgumentNotValidException` to 422 with field-level error details in the RFC 7807 body. Confirm no endpoint leaks a stack trace.
- [ ] **9.4** Configure CORS in Spring Security: allow only origins in `CORS_ALLOWED_ORIGINS` env var, allow methods GET/POST/PUT/DELETE/OPTIONS, allow headers Authorization/Content-Type/X-Correlation-ID, `allowCredentials = true` (required for cookie-based refresh token).
- [ ] **9.5** OWASP ASVS quick checklist — verify each item and leave a comment in `SECURITY.md`:
  - All DB queries use parameterised statements (JPA/JPQL); no string-concatenated SQL anywhere.
  - All secrets come from environment variables; grep for hardcoded credentials → zero results.
  - Sensitive fields (password, token, PII) are not written to logs; grep log statements → zero leaks.
  - AES-GCM encryption is active on the five specified patient profile fields; run a test that reads a row directly from DB and confirms the value is not plaintext.
  - JWT signing key length is at least 256 bits for HS256 or uses RS256 with a 2048-bit key.
- [ ] **9.6** Write Playwright E2E tests (requires `docker compose up` to be running):
  - **E2E-1 Patient consent flow**: register patient, receive verification email via Mailpit API, verify email, log in. Register doctor, verify email, log in. Admin logs in, approves doctor. Doctor looks up patient by WHRM ID, sends consent request. Patient logs in, sees pending request, approves. Doctor reads patient record (200). Patient revokes consent. Doctor attempts to read record → 403.
  - **E2E-2 Emergency scan**: navigate to `GET /api/v1/emergency/{token}` with a valid token, assert the response body contains only the allowed fields, assert an `emergency_access_events` row was created, assert an outbox notification row was queued.
  - **E2E-3 Admin doctor verification**: admin logs in, navigates to `/admin/doctors`, sees unverified doctor, clicks Approve, asserts doctor status changes to Verified, asserts the doctor can now call the patient-lookup endpoint (previously blocked).
- [ ] **9.7** Accessibility pass:
  - Run `axe-core` (via `@axe-core/playwright`) on all three dashboard pages in Playwright. Assert zero critical or serious violations.
  - Manually verify: all form inputs have `<label>` elements associated via `for`/`id`; all images have descriptive `alt` text; all icon-only buttons have `aria-label`; colour contrast passes WCAG AA for body text and interactive elements.
- [ ] **9.8** Load smoke test: write a k6 script `scripts/load-test.js` or a shell script `scripts/load-test.sh` that hits 5 endpoints concurrently: login, patient profile read, record list, consent list, public emergency endpoint. Run with 50 virtual users for 30 seconds against `http://localhost:8080`. Assert error rate < 1% and p95 response time < 2 seconds. Document the command to run it in `README.md`.
- [ ] **9.9** Write `README.md` at the repo root containing:
  - **Architecture diagram** (Mermaid `graph TD`) showing: Browser → Nginx → Spring Boot API → PostgreSQL; Spring Boot API → Mailpit; components labelled with their Docker service names and ports.
  - **Setup in 5 commands**: clone, `cp .env.example .env`, edit `.env` (note which variables must be changed), `docker compose up -d`, seed command.
  - **Demo accounts table** (email, password, role for all four seed accounts).
  - **API docs link**: `http://localhost:8080/swagger-ui.html` — note that Springdoc OpenAPI (`springdoc-openapi-starter-webmvc-ui`) must be added as a dependency and each controller annotated with `@Tag` and each endpoint with `@Operation`.
  - **Security notes section**: how field encryption works, JWT flow summary, how to rotate the encryption key, rate-limit thresholds, how to add a new IdentityProvider.
- [ ] **9.10** Add Springdoc OpenAPI dependency (`springdoc-openapi-starter-webmvc-ui`). Annotate all controllers with `@Tag(name = "...")` and all endpoints with `@Operation(summary = "...")` and `@ApiResponse`. Verify `/swagger-ui.html` loads and all endpoints are listed with correct HTTP methods, path parameters, and request/response schemas.
