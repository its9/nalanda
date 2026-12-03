-- Ensure each non-NULL BEL email belongs to only one employee.
ALTER TABLE employees
    ADD CONSTRAINT uq_employees_bel_email UNIQUE (bel_email);
