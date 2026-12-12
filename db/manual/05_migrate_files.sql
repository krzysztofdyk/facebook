-- =====================================================================================
-- FILES, STEP 2 of 4. Copies images and XML files to new columns. PostgreSQL.
-- Run by hand, ONCE. The application never runs this file. Independent of scripts 01 to 03.
--
-- HOW THE DATA LOOKS
--   Old application:  image.image_byte and xml.xml_byte (type oid) hold only the number of a
--                     "large object". The content is in a separate system table.
--   Current one:      image.image_data and xml.xml_data (type bytea) hold the content itself.
--
-- WHAT CHANGES
--   image.image_data, xml.xml_data   filled with a copy, only where they are still empty
--   file_migration                   new table with the size and MD5 of every old file
--   data_migration                   remembers that this script was run
--   Old columns and old content stay exactly as they were. Nothing is deleted.
--
-- ORDER
--   1. Stop the application.
--   2. Make a backup of the WHOLE database. Without -t and -n, because those leave files out:
--        pg_dump -h HOST -U USER -d DATABASE -F c -f before_files_migration.dump
--        pg_restore --list before_files_migration.dump
--   3. Run 04_check_files_before_migration.sql and read the results.
--   4. Run this script, best first on a copy of the database restored from the backup.
--   5. Run 06_verify_files.sql, start the current application and look at a few images.
--   6. After some time, when everything is confirmed, run 08_remove_old_files.sql.
--   To go back to the old application use 07_rollback_files.sql.
--
--   If the current application is started before this script, nothing is lost, but old images and
--   XML files answer 404 until the script is run.
--
-- RUNNING, as the user from DB_USERNAME
--   psql -h HOST -U USER -d DATABASE -v ON_ERROR_STOP=1 -f 05_migrate_files.sql
--   Trial run: change the last COMMIT to ROLLBACK.
--   Everything is one transaction, so after any error nothing is changed. In a graphical client
--   run the WHOLE file at once, and after an error run ROLLBACK.
--
-- ERRORS
--   "must_be_zero": a check failed. The message names it and says how many rows are wrong.
--   "large object ... does not exist": see query B in 04_check_files_before_migration.sql.
--   "data_migration_pkey": the script was already run.
-- =====================================================================================

BEGIN;

-- Fails at once if the application is still using these tables.
LOCK TABLE image, xml IN ACCESS EXCLUSIVE MODE NOWAIT;

CREATE TABLE IF NOT EXISTS data_migration (
    name       varchar(100) NOT NULL,
    applied_at timestamp    NOT NULL,
    CONSTRAINT data_migration_pkey PRIMARY KEY (name)
);
INSERT INTO data_migration (name, applied_at) VALUES ('files-to-bytea', CURRENT_TIMESTAMP);

ALTER TABLE image ADD COLUMN IF NOT EXISTS image_data bytea;
ALTER TABLE xml ADD COLUMN IF NOT EXISTS xml_data bytea;

-- 1. What is there now. copied = false: the current application already stored a newer file here.
CREATE TABLE file_migration (
    source     varchar(10) NOT NULL,
    row_id     bigint      NOT NULL,
    old_oid    oid         NOT NULL,
    size_bytes bigint      NOT NULL,
    md5        varchar(32) NOT NULL,
    copied     boolean     NOT NULL,
    CONSTRAINT file_migration_pkey PRIMARY KEY (source, row_id)
);
INSERT INTO file_migration
SELECT 'image', id, image_byte, length(lo_get(image_byte)), md5(lo_get(image_byte)), image_data IS NULL
FROM image WHERE image_byte IS NOT NULL;
INSERT INTO file_migration
SELECT 'xml', id, xml_byte, length(lo_get(xml_byte)), md5(lo_get(xml_byte)), xml_data IS NULL
FROM xml WHERE xml_byte IS NOT NULL;

-- 2. Copy.
UPDATE image SET image_data = lo_get(image_byte) WHERE image_byte IS NOT NULL AND image_data IS NULL;
UPDATE xml SET xml_data = lo_get(xml_byte) WHERE xml_byte IS NOT NULL AND xml_data IS NULL;

-- 3. Checks, still before COMMIT. Every number must be zero.
CREATE TEMPORARY TABLE migration_check (
    problem varchar(200) NOT NULL,
    wrong_rows bigint NOT NULL,
    CONSTRAINT must_be_zero CHECK (wrong_rows = 0)
);
INSERT INTO migration_check
SELECT 'files with an old version but no new one',
      (SELECT COUNT(*) FROM image WHERE image_byte IS NOT NULL AND image_data IS NULL)
    + (SELECT COUNT(*) FROM xml WHERE xml_byte IS NOT NULL AND xml_data IS NULL);
INSERT INTO migration_check
SELECT 'copied images that differ from the old ones', COUNT(*)
FROM file_migration f JOIN image i ON i.id = f.row_id
WHERE f.source = 'image' AND f.copied AND (length(i.image_data) <> f.size_bytes OR md5(i.image_data) <> f.md5);
INSERT INTO migration_check
SELECT 'copied XML files that differ from the old ones', COUNT(*)
FROM file_migration f JOIN xml x ON x.id = f.row_id
WHERE f.source = 'xml' AND f.copied AND (length(x.xml_data) <> f.size_bytes OR md5(x.xml_data) <> f.md5);
DROP TABLE migration_check;

COMMIT;
