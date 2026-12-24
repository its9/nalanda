SET @schema_name = DATABASE();

SET @legacy_foreign_key = (
    SELECT CONSTRAINT_NAME
    FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = @schema_name
      AND TABLE_NAME = 'programs'
      AND COLUMN_NAME = 'program_type_id'
      AND REFERENCED_TABLE_NAME IS NOT NULL
    LIMIT 1
);
SET @migration_sql = IF(
    @legacy_foreign_key IS NOT NULL,
    CONCAT('ALTER TABLE programs DROP FOREIGN KEY `',
           REPLACE(@legacy_foreign_key, '`', '``'), '`'),
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = @schema_name
          AND TABLE_NAME = 'programs'
          AND COLUMN_NAME = 'program_type_id'
    ),
    'ALTER TABLE programs DROP COLUMN program_type_id',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
