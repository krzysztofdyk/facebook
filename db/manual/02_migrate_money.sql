-- =====================================================================================
-- STEP 2 of 3. Converts old money data to minor units (grosze). PostgreSQL.
-- Run by hand, ONCE. The application never runs this file.
--
-- HOW THE DATA LOOKS
--   Old application:  account.balance and transfer.amount hold WHOLE units, 100 = 100 PLN.
--                     Accounts have no currency. There is no balance_operation table.
--   Current one:      the same columns hold MINOR units, 10000 = 100.00 PLN.
--                     Every balance change has a row in balance_operation, in minor units.
--   Without migration an old balance of 100 PLN is read as 1.00 PLN.
--
-- WHAT IS OLD
--   Account:   currency IS NULL. The current application always writes it.
--   Transfer:  no row in balance_operation points to it.
--
-- IF THE CURRENT APPLICATION WAS ALREADY USED ON OLD ACCOUNTS
--   Their balance mixes both units:  balance = old whole units + sum of operations in grosze.
--   So:  old part = balance - sum(operations),  correct balance = old part * 100 + sum(operations).
--   Amounts in balance_operation are already correct and stay. Only balance_after is corrected.
--
-- WHAT CHANGES
--   account.balance, account.currency (PLN)      old accounts only
--   transfer.amount                              old transfers only, by the currency of the transfer
--   balance_operation.balance_after              old accounts only
--   balance_operation                            one new OPENING row for each old account whose
--                                                old part is not zero, so that the balance always
--                                                equals the sum of operations
--   data_migration                               new table, remembers that this script was run
--   Nothing is deleted.
--
-- WHAT THIS SCRIPT CANNOT DETECT
--   Old balances already multiplied by hand. If you did that, do NOT run it.
--
-- BEFORE RUNNING
--   1. Stop the application.
--   2. Make a backup and check that the file is not empty:
--        pg_dump -h HOST -U USER -d DATABASE -F c -f before_money_migration.dump
--        pg_restore --list before_money_migration.dump
--   3. Run 01_check_before_migration.sql and read the results.
--   4. Best: restore the backup to a separate test database and run this script there first:
--        createdb -h HOST -U USER DATABASE_test
--        pg_restore -h HOST -U USER -d DATABASE_test before_money_migration.dump
--
-- RUNNING
--   psql -h HOST -U USER -d DATABASE -v ON_ERROR_STOP=1 -f 02_migrate_money.sql
--   Trial run: change the last COMMIT to ROLLBACK.
--   Everything is one transaction, so after any error nothing is changed. In a graphical client
--   run the WHOLE file at once, and after an error run ROLLBACK.
--
-- ERRORS
--   "must_be_zero": a precondition failed. The message names it and says how many rows are wrong.
--                   Do not remove the check. Find the reason first.
--   "data_migration_pkey": the script was already run. Do not run it again.
--
-- UNDO AFTER COMMIT
--   Only by restoring the backup, with the application stopped. Later changes are then lost.
-- =====================================================================================

BEGIN;

-- Fails at once if the application is still using these tables.
LOCK TABLE account, transfer IN ACCESS EXCLUSIVE MODE NOWAIT;

-- 1. Protection against a second run.
CREATE TABLE IF NOT EXISTS data_migration (
    name       varchar(100) NOT NULL,
    applied_at timestamp    NOT NULL,
    CONSTRAINT data_migration_pkey PRIMARY KEY (name)
);
INSERT INTO data_migration (name, applied_at) VALUES ('money-to-minor-units', CURRENT_TIMESTAMP);

-- 2. Structures that are missing if the current application was never started here.
ALTER TABLE account ADD COLUMN IF NOT EXISTS currency varchar(3);
CREATE TABLE IF NOT EXISTS balance_operation (
    id                      bigserial   NOT NULL PRIMARY KEY,
    account_id              bigint      NOT NULL,
    amount                  bigint      NOT NULL,
    balance_after           bigint      NOT NULL,
    currency                varchar(3)  NOT NULL,
    performed_at            timestamp   NOT NULL,
    performed_by_account_id bigint      NOT NULL,
    transfer_id             bigint,
    type                    varchar(30) NOT NULL
);

-- 3. What is old.
CREATE TEMPORARY TABLE old_account AS
SELECT a.id AS account_id,
       a.balance - COALESCE((SELECT SUM(o.amount) FROM balance_operation o WHERE o.account_id = a.id), 0) AS old_part
FROM account a
WHERE a.currency IS NULL;

-- Decimal places are the same as in Java, which the application uses. Unknown text counts as 2.
CREATE TEMPORARY TABLE old_transfer AS
SELECT t.id AS transfer_id,
       CASE
           WHEN t.currency IN ('ADP','BEF','BIF','BYB','BYR','CLP','DJF','ESP','GNF','GRD','ISK','ITL','JPY','KMF','KRW','LUF','MGF','PTE','PYG','ROL','RWF','TPE','TRL','UGX','UYI','VND','VUV','XAF','XOF','XPF') THEN 1
           WHEN t.currency IN ('BHD','IQD','JOD','KWD','LYD','OMR','TND') THEN 1000
           WHEN t.currency IN ('CLF') THEN 10000
           ELSE 100
       END AS factor
FROM transfer t
WHERE NOT EXISTS (SELECT 1 FROM balance_operation o WHERE o.transfer_id = t.id);

-- 4. Preconditions. Every number must be zero, otherwise the script stops here.
CREATE TEMPORARY TABLE migration_check (
    problem varchar(200) NOT NULL,
    wrong_rows bigint NOT NULL,
    CONSTRAINT must_be_zero CHECK (wrong_rows = 0)
);

INSERT INTO migration_check
SELECT 'accounts without a balance', COUNT(*) FROM account WHERE balance IS NULL;

INSERT INTO migration_check
SELECT 'new accounts whose balance differs from the sum of their operations', COUNT(*)
FROM account a
WHERE a.currency IS NOT NULL
  AND a.balance <> COALESCE((SELECT SUM(o.amount) FROM balance_operation o WHERE o.account_id = a.id), 0);

INSERT INTO migration_check
SELECT 'operations of old accounts that are OPENING or not in PLN', COUNT(*)
FROM balance_operation o
WHERE o.account_id IN (SELECT account_id FROM old_account)
  AND (o.type = 'OPENING' OR o.currency <> 'PLN');

INSERT INTO migration_check
SELECT 'operations whose balance_after does not follow from the earlier ones', COUNT(*)
FROM balance_operation o
WHERE o.balance_after <> COALESCE((SELECT src.old_part FROM old_account src WHERE src.account_id = o.account_id), 0)
    + (SELECT SUM(e.amount) FROM balance_operation e WHERE e.account_id = o.account_id AND e.id <= o.id);

INSERT INTO migration_check
SELECT 'operations of a missing account or transfer', COUNT(*)
FROM balance_operation o
WHERE NOT EXISTS (SELECT 1 FROM account a WHERE a.id = o.account_id)
   OR (o.transfer_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM transfer t WHERE t.id = o.transfer_id));

INSERT INTO migration_check
SELECT 'new transfers that do not match their two operations', COUNT(*)
FROM transfer t
WHERE t.id NOT IN (SELECT transfer_id FROM old_transfer)
  AND ((SELECT COUNT(*) FROM balance_operation o WHERE o.transfer_id = t.id) <> 2
    OR NOT EXISTS (SELECT 1 FROM balance_operation o WHERE o.transfer_id = t.id AND o.type = 'TRANSFER_OUT'
                   AND o.account_id = t.from_account_id AND o.amount = -t.amount AND o.currency = t.currency)
    OR NOT EXISTS (SELECT 1 FROM balance_operation o WHERE o.transfer_id = t.id AND o.type = 'TRANSFER_IN'
                   AND o.account_id = t.to_account_id AND o.amount = t.amount AND o.currency = t.currency));

-- 5. Migration. balance + old_part * 99 is the same as old_part * 100 + sum of operations.
UPDATE balance_operation
SET balance_after = balance_after + 99 * (SELECT src.old_part FROM old_account src WHERE src.account_id = balance_operation.account_id)
WHERE account_id IN (SELECT account_id FROM old_account);

UPDATE account
SET balance  = balance + 99 * (SELECT src.old_part FROM old_account src WHERE src.account_id = account.id),
    currency = 'PLN'
WHERE id IN (SELECT account_id FROM old_account);

UPDATE transfer
SET amount = amount * (SELECT src.factor FROM old_transfer src WHERE src.transfer_id = transfer.id)
WHERE id IN (SELECT transfer_id FROM old_transfer);

-- For accounts used after the upgrade this row has a higher id than operations that came after it.
INSERT INTO balance_operation
    (account_id, type, amount, balance_after, currency, transfer_id, performed_by_account_id, performed_at)
SELECT src.account_id, 'OPENING', src.old_part * 100, src.old_part * 100, 'PLN', CAST(NULL AS bigint), src.account_id,
       COALESCE((SELECT MIN(o.performed_at) FROM balance_operation o WHERE o.account_id = src.account_id), CURRENT_TIMESTAMP)
FROM old_account src
WHERE src.old_part <> 0;

-- 6. Final checks, still before COMMIT.
INSERT INTO migration_check
SELECT 'after migration: accounts whose balance differs from the sum of operations', COUNT(*)
FROM account a
WHERE a.balance <> COALESCE((SELECT SUM(o.amount) FROM balance_operation o WHERE o.account_id = a.id), 0);

INSERT INTO migration_check
SELECT 'after migration: accounts without a currency', COUNT(*) FROM account WHERE currency IS NULL;

DROP TABLE migration_check;
DROP TABLE old_transfer;
DROP TABLE old_account;

COMMIT;
