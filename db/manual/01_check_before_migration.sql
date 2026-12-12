-- =====================================================================================
-- STEP 1 of 3. READ ONLY. Changes nothing, only shows what is in the database.
-- PostgreSQL. Run the queries one by one and look at the results.
-- =====================================================================================

-- A. Was the version with amounts in grosze already started on this database?
--    NULL = no, the table does not exist yet. Otherwise it was.
SELECT to_regclass('balance_operation') AS balance_operation_table;

-- B. Old accounts (no currency) and new ones. Works also when the currency column is missing.
SELECT to_jsonb(a) ->> 'currency' AS currency, COUNT(*) AS accounts, SUM(balance) AS sum_of_balances
FROM account a
GROUP BY 1
ORDER BY 1;

-- C. Currencies written in transfers. The old application accepted any text and ignored it when
--    it changed balances. Migration treats all OLD ACCOUNTS as PLN. If an old account was really
--    kept in another currency, do NOT run step 2 before that is decided.
SELECT currency, COUNT(*) AS transfers, SUM(amount) AS sum_of_amounts
FROM transfer
GROUP BY currency
ORDER BY currency;

-- D. Unusual data. NULL balance stops step 2. A negative balance does not, but check why it is there.
SELECT id, login, balance FROM account WHERE balance IS NULL OR balance < 0 ORDER BY id;
SELECT id, amount, currency FROM transfer WHERE amount IS NULL OR amount <= 0 ORDER BY id;

-- E. Duplicates that stop step 3. Expected: no rows.
SELECT LOWER(login) AS login, COUNT(*) AS accounts FROM account GROUP BY LOWER(login) HAVING COUNT(*) > 1;
SELECT LOWER(email) AS email, COUNT(*) AS accounts FROM account GROUP BY LOWER(email) HAVING COUNT(*) > 1;

-- F. Accounts with more than one image. The application cannot load such accounts. Expected: no rows.
--    Choose by hand which image to keep.
SELECT account_id, COUNT(*) AS images FROM image GROUP BY account_id HAVING COUNT(*) > 1;
