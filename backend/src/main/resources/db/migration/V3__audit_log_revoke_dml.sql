-- V3: Revoke UPDATE and DELETE on audit_log from the application DB user.
-- This enforces the append-only guarantee at the database level.
REVOKE UPDATE, DELETE ON audit_log FROM whrm_app_user;
