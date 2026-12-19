-- V3: Revoke UPDATE and DELETE on audit_log from the application DB user.
-- This enforces the append-only guarantee at the database level.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM pg_roles
        WHERE rolname = 'whrm_app_user'
    ) THEN
        EXECUTE 'REVOKE UPDATE, DELETE ON audit_log FROM whrm_app_user';
    END IF;
END
$$;
