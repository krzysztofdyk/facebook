-- =====================================================================================
-- FILES, STEP 3 of 4. READ ONLY. Compares new files with the old ones. May be run many times,
-- also while the application is working, until 08_remove_old_files.sql is run.
-- Run it as the user from DB_USERNAME.
-- =====================================================================================

-- A. Summary. Directly after 05_migrate_files.sql: "identical" equals "old_files", unless
--    "not_copied" is above zero. "missing" and "old_damaged" must always be 0.
--    Later "changed" and "deleted" grow when users replace or delete files. That is normal.
WITH files AS (
    SELECT f.source, f.copied, f.md5, i.id AS existing_id, md5(i.image_data) AS new_md5, md5(lo_get(f.old_oid)) AS old_md5
    FROM file_migration f LEFT JOIN image i ON i.id = f.row_id WHERE f.source = 'image'
    UNION ALL
    SELECT f.source, f.copied, f.md5, x.id, md5(x.xml_data), md5(lo_get(f.old_oid))
    FROM file_migration f LEFT JOIN xml x ON x.id = f.row_id WHERE f.source = 'xml'
)
SELECT source,
       COUNT(*)                                                           AS old_files,
       COUNT(*) FILTER (WHERE new_md5 = md5)                              AS identical,
       COUNT(*) FILTER (WHERE new_md5 <> md5)                             AS changed,
       COUNT(*) FILTER (WHERE existing_id IS NULL)                        AS deleted,
       COUNT(*) FILTER (WHERE NOT copied)                                 AS not_copied,
       COUNT(*) FILTER (WHERE existing_id IS NOT NULL AND new_md5 IS NULL) AS missing,
       COUNT(*) FILTER (WHERE old_md5 <> md5)                             AS old_damaged
FROM files
GROUP BY source
ORDER BY source;

-- B. Files that are not the same as the old ones. Directly after 05_migrate_files.sql only those
--    with copied = false, uploaded by the current application before the migration.
SELECT 'image' AS source, f.row_id, f.copied, f.size_bytes AS old_size, length(i.image_data) AS new_size
FROM file_migration f JOIN image i ON i.id = f.row_id
WHERE f.source = 'image' AND md5(i.image_data) IS DISTINCT FROM f.md5
UNION ALL
SELECT 'xml', f.row_id, f.copied, f.size_bytes, length(x.xml_data)
FROM file_migration f JOIN xml x ON x.id = f.row_id
WHERE f.source = 'xml' AND md5(x.xml_data) IS DISTINCT FROM f.md5
ORDER BY 1, 2;
