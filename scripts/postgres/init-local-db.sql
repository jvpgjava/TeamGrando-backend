-- Provision isolated native PostgreSQL databases and least-privilege roles for Team Grando (dev & test).
-- Never hardcode credentials. Execute with psql variables, for example:
--   psql -h 127.0.0.1 -p 5432 -U postgres -v ON_ERROR_STOP=1 \
--     -v dev_app_password='...' -v dev_migrator_password='...' \
--     -v test_app_password='...' -v test_migrator_password='...' \
--     -f scripts/postgres/init-local-db.sql

SELECT format('CREATE ROLE teamgrando_migrator LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE', :'dev_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'teamgrando_migrator')\gexec

SELECT format('ALTER ROLE teamgrando_migrator WITH PASSWORD %L', :'dev_migrator_password')\gexec

SELECT format('CREATE ROLE teamgrando_app LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE', :'dev_app_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'teamgrando_app')\gexec

SELECT format('ALTER ROLE teamgrando_app WITH PASSWORD %L', :'dev_app_password')\gexec

SELECT 'CREATE DATABASE teamgrando_dev OWNER teamgrando_migrator ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'teamgrando_dev')\gexec

\connect teamgrando_dev
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE teamgrando_dev FROM PUBLIC;
GRANT CONNECT ON DATABASE teamgrando_dev TO teamgrando_migrator, teamgrando_app;
ALTER SCHEMA public OWNER TO teamgrando_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO teamgrando_migrator;
GRANT USAGE ON SCHEMA public TO teamgrando_app;
ALTER DEFAULT PRIVILEGES FOR ROLE teamgrando_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO teamgrando_app;
ALTER DEFAULT PRIVILEGES FOR ROLE teamgrando_migrator IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO teamgrando_app;

\connect postgres
SELECT format('CREATE ROLE teamgrando_test_migrator LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE', :'test_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'teamgrando_test_migrator')\gexec

SELECT format('ALTER ROLE teamgrando_test_migrator WITH PASSWORD %L', :'test_migrator_password')\gexec

SELECT format('CREATE ROLE teamgrando_test_app LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE', :'test_app_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'teamgrando_test_app')\gexec

SELECT format('ALTER ROLE teamgrando_test_app WITH PASSWORD %L', :'test_app_password')\gexec

SELECT 'CREATE DATABASE teamgrando_test OWNER teamgrando_test_migrator ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'teamgrando_test')\gexec

\connect teamgrando_test
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE teamgrando_test FROM PUBLIC;
GRANT CONNECT ON DATABASE teamgrando_test TO teamgrando_test_migrator, teamgrando_test_app;
ALTER SCHEMA public OWNER TO teamgrando_test_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO teamgrando_test_migrator;
GRANT USAGE ON SCHEMA public TO teamgrando_test_app;
ALTER DEFAULT PRIVILEGES FOR ROLE teamgrando_test_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO teamgrando_test_app;
ALTER DEFAULT PRIVILEGES FOR ROLE teamgrando_test_migrator IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO teamgrando_test_app;
