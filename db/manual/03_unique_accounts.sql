-- =====================================================================================
-- STEP 3 of 3. Unique logins and emails. PostgreSQL. Run by hand, with the application stopped
-- and after a backup (see 02_migrate_money.sql). It may be run again.
--
-- Why by hand: with ddl-auto=update Hibernate tries to add uk_account_login and uk_account_email
-- itself, but when there are duplicates it only writes a warning to the log and the application
-- starts WITHOUT the protection.
--
-- If this script stops with "could not create unique index", find the duplicates with query E of
-- 01_check_before_migration.sql and decide by hand which account keeps the login or email. For
-- the other one use for example:
--     UPDATE account SET login = 'new-login' WHERE id = 123;
-- Do not delete accounts, transfers point to them.
-- =====================================================================================

BEGIN;

ALTER TABLE account DROP CONSTRAINT IF EXISTS uk_account_login;
ALTER TABLE account ADD CONSTRAINT uk_account_login UNIQUE (login);
ALTER TABLE account DROP CONSTRAINT IF EXISTS uk_account_email;
ALTER TABLE account ADD CONSTRAINT uk_account_email UNIQUE (email);

-- Also treats "Anna" and "anna" as the same, even for two registrations at the same moment.
CREATE UNIQUE INDEX IF NOT EXISTS uk_account_login_lower ON account (LOWER(login));
CREATE UNIQUE INDEX IF NOT EXISTS uk_account_email_lower ON account (LOWER(email));

COMMIT;
