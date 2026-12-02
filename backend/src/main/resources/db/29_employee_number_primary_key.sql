-- Back up the database before applying this migration. It replaces employees.id
-- with a numeric employee_number and migrates every existing employee relationship.
ALTER TABLE users DROP FOREIGN KEY fk_user_employee;
ALTER TABLE nominations DROP FOREIGN KEY fk_nomination_employee;
ALTER TABLE attendance DROP FOREIGN KEY fk_attendance_employee;
ALTER TABLE feedback DROP FOREIGN KEY fk_feedback_employee;
ALTER TABLE test_results DROP FOREIGN KEY fk_test_result_employee;

ALTER TABLE users MODIFY employee_id BIGINT UNSIGNED NULL;
ALTER TABLE nominations MODIFY employee_id BIGINT UNSIGNED NOT NULL;
ALTER TABLE attendance MODIFY employee_id BIGINT UNSIGNED NOT NULL;
ALTER TABLE feedback MODIFY employee_id BIGINT UNSIGNED NOT NULL;
ALTER TABLE test_results MODIFY employee_id BIGINT UNSIGNED NOT NULL;

UPDATE users u
JOIN employees e ON e.id = u.employee_id
SET u.employee_id = CAST(e.employee_number AS UNSIGNED);

UPDATE nominations n
JOIN employees e ON e.id = n.employee_id
SET n.employee_id = CAST(e.employee_number AS UNSIGNED);

UPDATE attendance a
JOIN employees e ON e.id = a.employee_id
SET a.employee_id = CAST(e.employee_number AS UNSIGNED);

UPDATE feedback f
JOIN employees e ON e.id = f.employee_id
SET f.employee_id = CAST(e.employee_number AS UNSIGNED);

UPDATE test_results tr
JOIN employees e ON e.id = tr.employee_id
SET tr.employee_id = CAST(e.employee_number AS UNSIGNED);

ALTER TABLE employees
    DROP INDEX employee_number,
    DROP PRIMARY KEY,
    DROP COLUMN id,
    MODIFY employee_number BIGINT UNSIGNED NOT NULL,
    ADD PRIMARY KEY (employee_number);

ALTER TABLE users
    ADD CONSTRAINT fk_user_employee FOREIGN KEY (employee_id)
        REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE SET NULL;
ALTER TABLE nominations
    ADD CONSTRAINT fk_nomination_employee FOREIGN KEY (employee_id)
        REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE RESTRICT;
ALTER TABLE attendance
    ADD CONSTRAINT fk_attendance_employee FOREIGN KEY (employee_id)
        REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE RESTRICT;
ALTER TABLE feedback
    ADD CONSTRAINT fk_feedback_employee FOREIGN KEY (employee_id)
        REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE RESTRICT;
ALTER TABLE test_results
    ADD CONSTRAINT fk_test_result_employee FOREIGN KEY (employee_id)
        REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE RESTRICT;
