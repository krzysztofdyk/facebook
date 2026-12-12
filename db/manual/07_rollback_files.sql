-- =====================================================================================
-- FILES, UNDO. Prepares the database for the application from before this change (local Git tag
-- before-bytea). PostgreSQL. Run by hand, only when going back.
--
-- Current files are not lost: those added or replaced by the current application are written back
-- to the old place and compared. Only then the new columns are removed. It works also after
-- 08_remove_old_files.sql, and when 05_migrate_files.sql was never run.
--
-- ORDER
--   1. Stop the application.
--   2. Make a backup of the whole database, as described in 05_migrate_files.sql.
--   3. Run this script as the user from DB_USERNAME. After another user the old application could
--      not read the files:
--        psql -h HOST -U USER -d DATABASE -v ON_ERROR_STOP=1 -f 07_rollback_files.sql
--   4. Start the old version of the application. Later 05_migrate_files.sql may be run again.
--
-- Everything is one transaction, so after any error nothing is changed.
-- =====================================================================================

BEGIN;

LOCK TABLE image, xml IN ACCESS EXCLUSIVE MODE NOWAIT;

ALTER TABLE image ADD COLUMN IF NOT EXISTS image_byte oid;
ALTER TABLE xml ADD COLUMN IF NOT EXISTS xml_byte oid;

-- Unchanged files keep their old large object. A row without new content was never migrated.
UPDATE image SET image_byte = lo_from_bytea(0, image_data)
WHERE image_data IS NOT NULL AND (image_byte IS NULL OR lo_get(image_byte) <> image_data);
UPDATE xml SET xml_byte = lo_from_bytea(0, xml_data)
WHERE xml_data IS NOT NULL AND (xml_byte IS NULL OR lo_get(xml_byte) <> xml_data);

CREATE TEMPORARY TABLE migration_check (
    problem varchar(200) NOT NULL,
    wrong_rows bigint NOT NULL,
    CONSTRAINT must_be_zero CHECK (wrong_rows = 0)
);
INSERT INTO migration_check
SELECT 'images not written back correctly', COUNT(*) FROM image
WHERE image_data IS NOT NULL AND md5(lo_get(image_byte)) IS DISTINCT FROM md5(image_data);
INSERT INTO migration_check
SELECT 'XML files not written back correctly', COUNT(*) FROM xml
WHERE xml_data IS NOT NULL AND md5(lo_get(xml_byte)) IS DISTINCT FROM md5(xml_data);
DROP TABLE migration_check;

ALTER TABLE image DROP COLUMN IF EXISTS image_data;
ALTER TABLE xml DROP COLUMN IF EXISTS xml_data;
DROP TABLE IF EXISTS file_migration;
CREATE TABLE IF NOT EXISTS data_migration (
    name       varchar(100) NOT NULL,
    applied_at timestamp    NOT NULL,
    CONSTRAINT data_migration_pkey PRIMARY KEY (name)
);
DELETE FROM data_migration WHERE name = 'files-to-bytea';

COMMIT;
