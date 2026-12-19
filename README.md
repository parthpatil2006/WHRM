# WHRM — World Health Record Management

Consent-first longitudinal health record platform with AES-256-GCM field encryption, immutable versioned records, append-only audit logging, emergency QR access, and printable PDF/CSV exports.

## Architecture

```mermaid
graph TD
    Browser["Browser (React + Vite SPA)"] -->|HTTP :3000| Nginx["web (Nginx :80)"]
    Nginx -->|"/api/* & /actuator/*"| API["api (Spring Boot 3 / Java 21 :8080)"]
    Nginx -->|"Static bundle"| Dist["./frontend/dist"]
    API -->|"JDBC :5432"| Postgres["postgres (PostgreSQL 16)"]
    API -->|"SMTP :1025"| Mailpit["mailpit (Mailpit UI :8025)"]
```

## Quick Start (5 Commands)

```bash
git clone <your-repo-url> && cd WHRM
cp .env.example .env
# Edit .env — set strong POSTGRES_PASSWORD, SPRING_DATASOURCE_PASSWORD, JWT_SECRET (>=32 chars), and FIELD_ENCRYPTION_KEY (64 hex chars)
npm --prefix frontend install && npm --prefix frontend run build
docker compose up -d --build
```

Demo seed data (`SPRING_PROFILES_ACTIVE=seed`) is enabled by default in `docker-compose.yml`.

- **Web App**: http://localhost:3000
- **API Base**: http://localhost:8080
- **Swagger UI / OpenAPI**: http://localhost:8080/swagger-ui.html
- **Health Check**: http://localhost:8080/actuator/health
- **Mailpit Email UI**: http://localhost:8025

## Demo Accounts (`seed` profile)

| Email | Password | Role | Notes |
|---|---|---|---|
| `patient@demo.whrm` | `Demo@Patient123` | `PATIENT` | Includes profile, WHRM ID, allergy, condition, medication & sample record |
| `doctor.unverified@demo.whrm` | `Demo@Doctor123` | `DOCTOR` | Awaiting admin verification (`403` on lookup until approved) |
| `doctor.verified@demo.whrm` | `Demo@Doctor123` | `DOCTOR` | Admin-verified; can lookup patients & request consent |
| `admin@demo.whrm` | `Demo@Admin123` | `ADMIN` | Doctor verification queue, emergency review, audit search & reports |

## Local Development

```bash
# 1. Start Postgres & Mailpit only
docker compose up -d postgres mailpit

# 2. Run Spring Boot API locally (reads root .env automatically)
./backend/gradlew -p backend bootRun --args='--spring.profiles.active=seed'

# 3. Run Vite dev server (proxies /api and /actuator to localhost:8080)
npm --prefix frontend run dev
```

## Docker Compose Deployment Modes

### Local PostgreSQL mode

This is the default Compose behavior. It starts local PostgreSQL, Mailpit, the API, and the web frontend:

```bash
docker compose up -d --build
```

To run only local infrastructure and the API locally:

```bash
docker compose up -d postgres mailpit
./backend/gradlew -p backend bootRun --args='--spring.profiles.active=seed'
```

### Neon PostgreSQL mode

Set Neon credentials in the existing `.env` file or provide them in the shell. Do not commit them.

```bash
docker compose -f docker-compose.yml -f docker-compose.neon.yml up -d --build
```

The Neon override leaves Mailpit, the API, and the web frontend enabled, while disabling and not requiring the local `postgres` service.

Required environment variables:

1. `SPRING_DATASOURCE_URL`: pooled Neon JDBC URL, including `?sslmode=require`.
2. `SPRING_DATASOURCE_USERNAME`: Neon database role.
3. `SPRING_DATASOURCE_PASSWORD`: the password for that role.

Example URL format (replace placeholders; never commit the real password):

```text
SPRING_DATASOURCE_URL=jdbc:postgresql://<pooled-host>/neondb?sslmode=require
SPRING_DATASOURCE_USERNAME=<neon-role>
SPRING_DATASOURCE_PASSWORD=<neon-password>
```

## Verification & Load Testing

```bash
# Backend Checkstyle + JUnit integration tests
./backend/gradlew -p backend check

# Frontend lint, tests & production build
npm --prefix frontend run lint && npm --prefix frontend test -- --run && npm --prefix frontend run build

# Load smoke test (requires k6 for full 50-VU test, falls back to concurrent curl check)
./scripts/load-test.sh
```

## Security & Extensibility Notes

- **Field Encryption**: `patient_profiles` fields (`address`, `emergency_contact_name`, `emergency_contact_phone`, `insurer_name`, `insurer_policy_number`) are encrypted at rest with AES-256-GCM (random 12-byte IV + 128-bit auth tag) using `FIELD_ENCRYPTION_KEY`.
- **Key Rotation**: To rotate `FIELD_ENCRYPTION_KEY`, decrypt persisted rows using the old key and re-encrypt with the new key inside a maintenance migration window.
- **JWT & Refresh Flow**: Access tokens (HS256, 15 min TTL) are held in memory; refresh tokens (7 day TTL, SHA-256 hashed in `refresh_tokens`) travel only in `httpOnly; SameSite=Strict` cookies with family-based reuse detection.
- **Rate Limits**: Bucket4j enforces 5/min on `/api/v1/auth/login`, 3/min on `/api/v1/auth/register` and `/api/v1/auth/password-reset/request`, and 20/min per IP on `GET /api/v1/emergency/{token}`.
- **Extending Auth**: Implement `com.whrm.auth.IdentityProvider` as a Spring `@Component` (e.g. for Aadhaar, OTP, or biometric verification).
- **Production Deployment**: Set `COOKIE_SECURE=true`, use HTTPS termination in front of Nginx/API, disable `seed` profile (`SPRING_PROFILES_ACTIVE=prod`), restrict `CORS_ALLOWED_ORIGINS` to your exact HTTPS origin, and back up `postgres_data` and `whrm_uploads` volumes.
