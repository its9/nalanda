-- Apply once to an existing database after 32_employee_department_to_sbu.sql.
-- Convert the legacy employee SBU text and Unit columns into a normalized SBU reference.
CREATE TABLE IF NOT EXISTS sbu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    unit_id BIGINT NOT NULL,
    sbu_code VARCHAR(20) NOT NULL,
    sbu_name VARCHAR(100) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sbu_unit FOREIGN KEY (unit_id) REFERENCES units(id) ON UPDATE CASCADE ON DELETE RESTRICT,
    UNIQUE (unit_id, sbu_code),
    UNIQUE (unit_id, sbu_name)
);

ALTER TABLE employees
    ADD COLUMN sbu_id BIGINT NULL;

INSERT INTO sbu (unit_id, sbu_code, sbu_name)
SELECT source.unit_id,
       CONCAT(
           LEFT(COALESCE(NULLIF(UPPER(REPLACE(REPLACE(source.sbu_name, ' ', ''), '-', '')), ''), 'SBU'), 11),
           '-',
           UPPER(LEFT(SHA2(CONCAT(source.unit_id, ':', source.sbu_name), 256), 8))
       ),
       source.sbu_name
FROM (
    SELECT DISTINCT unit_id, TRIM(sbu) AS sbu_name
    FROM employees
    WHERE sbu IS NOT NULL AND TRIM(sbu) <> ''
) source
WHERE NOT EXISTS (
    SELECT 1 FROM sbu existing
    WHERE existing.unit_id = source.unit_id AND existing.sbu_name = source.sbu_name
);

UPDATE employees e
JOIN sbu s ON s.unit_id = e.unit_id AND s.sbu_name = TRIM(e.sbu)
SET e.sbu_id = s.id;

ALTER TABLE employees
    DROP FOREIGN KEY fk_employee_unit,
    DROP COLUMN unit_id,
    DROP COLUMN sbu,
    MODIFY COLUMN sbu_id BIGINT NOT NULL,
    ADD CONSTRAINT fk_employee_sbu FOREIGN KEY (sbu_id) REFERENCES sbu(id) ON UPDATE CASCADE ON DELETE RESTRICT;
