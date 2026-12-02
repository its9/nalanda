-- Stores the employee's actual joining date for employee metrics and exports.
ALTER TABLE employees
    ADD COLUMN joining_date DATE NULL;
