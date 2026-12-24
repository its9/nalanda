SET @schema_name = DATABASE();

SET @migration_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = @schema_name
          AND TABLE_NAME = 'programs'
          AND COLUMN_NAME = 'program_type_id'
          AND IS_NULLABLE = 'NO'
    ),
    'ALTER TABLE programs MODIFY COLUMN program_type_id BIGINT NULL',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
