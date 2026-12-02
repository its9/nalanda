-- Back up the database before applying this migration.
-- Add a replacement lookup index before dropping the legacy unique index used by the foreign key.
ALTER TABLE nominations
    ADD INDEX idx_nominations_program_employee (program_id, employee_id);

SET @nomination_legacy_unique_index = (
    SELECT index_name
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'nominations'
      AND non_unique = 0
    GROUP BY index_name
    HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') = 'program_id,employee_id'
    LIMIT 1
);

SET @drop_nomination_legacy_unique_sql = IF(
    @nomination_legacy_unique_index IS NULL,
    'SELECT 1',
    CONCAT('ALTER TABLE nominations DROP INDEX `', @nomination_legacy_unique_index, '`')
);
PREPARE drop_nomination_legacy_unique FROM @drop_nomination_legacy_unique_sql;
EXECUTE drop_nomination_legacy_unique;
DEALLOCATE PREPARE drop_nomination_legacy_unique;
