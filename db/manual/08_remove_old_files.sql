-- =====================================================================================
-- FILES, STEP 4 of 4. DELETES THE OLD COPIES. PostgreSQL. Run by hand, at the very end.
--
-- Run it only when 06_verify_files.sql shows no problems, the application has been working for
-- some time, and you have a fresh backup of the whole database. Old content of replaced and
-- deleted files can then be restored only from a backup. Current files are not touched.
--
-- Run with the application stopped, as the user from DB_USERNAME:
--   psql -h HOST -U USER -d DATABASE -v ON_ERROR_STOP=1 -f 08_remove_old_files.sql
--
-- It deletes only files listed in file_migration. Other large objects in the database stay.
-- "must_be_zero" means that something was not migrated. Then nothing is deleted.
-- =====================================================================================

BEGIN;

LOCK TABLE image, xml IN ACCESS EXCLUSIVE MODE NOWAIT;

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
SELECT 'old files that were not migrated',
      (SELECT COUNT(*) FROM image i WHERE i.image_byte IS NOT NULL AND NOT EXISTS
          (SELECT 1 FROM file_migration f WHERE f.source = 'image' AND f.row_id = i.id AND f.old_oid = i.image_byte))
    + (SELECT COUNT(*) FROM xml x WHERE x.xml_byte IS NOT NULL AND NOT EXISTS
          (SELECT 1 FROM file_migration f WHERE f.source = 'xml' AND f.row_id = x.id AND f.old_oid = x.xml_byte));
DROP TABLE migration_check;

SELECT COUNT(lo_unlink(src.old_oid)) AS removed_old_files
FROM (SELECT DISTINCT f.old_oid FROM file_migration f JOIN pg_largeobject_metadata m ON m.oid = f.old_oid) src;

ALTER TABLE image DROP COLUMN image_byte;
ALTER TABLE xml DROP COLUMN xml_byte;

COMMIT;
