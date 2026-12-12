-- =====================================================================================
-- FILES, STEP 1 of 4. READ ONLY. Shows images and XML files stored in the old way.
-- PostgreSQL. Run it as the user from DB_USERNAME. Only that user (or a superuser) may read the files.
-- If it says that image_byte does not exist, there is nothing to migrate: the database is new,
-- or 08_remove_old_files.sql was already run.
-- =====================================================================================

-- A. Expected type: oid, twice. With any other type do NOT run step 2.
SELECT table_name, column_name, data_type
FROM information_schema.columns
WHERE table_schema = current_schema() AND column_name IN ('image_byte', 'xml_byte')
ORDER BY table_name;

-- B. Files whose content is missing. They stop step 2. Expected: no rows.
SELECT 'image' AS source, i.id AS row_id, i.image_byte AS old_oid FROM image i
WHERE i.image_byte IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pg_largeobject_metadata m WHERE m.oid = i.image_byte)
UNION ALL
SELECT 'xml', x.id, x.xml_byte FROM xml x
WHERE x.xml_byte IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pg_largeobject_metadata m WHERE m.oid = x.xml_byte);

-- C. Number and size of files. Step 2 needs at least this much free disk space, twice to be safe.
SELECT 'image' AS source, COUNT(*) AS all_rows, COUNT(image_byte) AS files, pg_size_pretty(SUM(length(lo_get(image_byte)))) AS size FROM image
UNION ALL
SELECT 'xml', COUNT(*), COUNT(xml_byte), pg_size_pretty(SUM(length(lo_get(xml_byte)))) FROM xml;

-- D. Accounts with more than one image. Not an error: the newest image is used, nothing is deleted.
SELECT account_id, COUNT(*) AS images FROM image GROUP BY account_id HAVING COUNT(*) > 1;

-- E. Old content that no row uses, for example of images replaced earlier. These scripts leave it alone.
SELECT COUNT(*) AS unused_large_objects FROM pg_largeobject_metadata m
WHERE NOT EXISTS (SELECT 1 FROM image i WHERE i.image_byte = m.oid)
  AND NOT EXISTS (SELECT 1 FROM xml x WHERE x.xml_byte = m.oid);
