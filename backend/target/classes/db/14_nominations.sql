-- Creates the nominations table and documents its stored relationships.
CREATE TABLE nominations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    program_id BIGINT NOT NULL,
    employee_id BIGINT UNSIGNED NOT NULL,
    nomination_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NOMINATED',
    remarks TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_nomination_program FOREIGN KEY (program_id) REFERENCES programs(id) ON DELETE CASCADE,
    CONSTRAINT fk_nomination_employee FOREIGN KEY (employee_id) REFERENCES employees(employee_number) ON UPDATE CASCADE ON DELETE RESTRICT,
    KEY idx_nominations_program_employee (program_id, employee_id)
);
