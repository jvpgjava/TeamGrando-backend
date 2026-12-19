-- Baseline infrastructure migration for F01.
-- Intentionally creates no premature domain tables; validates database encoding readiness.
DO $$
BEGIN
    IF current_setting('server_encoding') <> 'UTF8' THEN
        RAISE EXCEPTION 'Team Grando requires UTF8 database encoding, found: %', current_setting('server_encoding');
    END IF;
END
$$;
