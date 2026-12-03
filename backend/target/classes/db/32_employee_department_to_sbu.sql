-- Apply once to an existing database after 27_employee_sbu.sql.
-- Preserve the department name for employees whose SBU has not been set.
UPDATE employees e
JOIN departments d ON d.id = e.department_id
SET e.sbu = d.dept_name
WHERE e.sbu IS NULL OR TRIM(e.sbu) = '';

ALTER TABLE employees
    DROP FOREIGN KEY fk_employee_department,
    DROP COLUMN department_id;
