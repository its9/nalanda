SET @program_id_type = (
    SELECT COLUMN_TYPE
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'programs'
      AND COLUMN_NAME = 'id'
    LIMIT 1
);
SET @create_table_sql = IF(
    EXISTS (
        SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'program_certifications'
    ),
    'SELECT 1',
    CONCAT(
        'CREATE TABLE program_certifications (',
        'id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,',
        'program_id ', @program_id_type, ' NOT NULL,',
        'employee_id VARCHAR(20) NOT NULL,',
        'employee_name VARCHAR(200) NULL,',
        'certification_date DATE NOT NULL,',
        'created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,',
        'PRIMARY KEY (id),',
        'UNIQUE KEY uq_program_certifications_program_employee (program_id, employee_id),',
        'KEY idx_program_certifications_employee (employee_id),',
        'CONSTRAINT fk_program_certifications_program ',
        'FOREIGN KEY (program_id) REFERENCES programs(id) ON DELETE CASCADE',
        ') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4'
    )
);
PREPARE migration_statement FROM @create_table_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
