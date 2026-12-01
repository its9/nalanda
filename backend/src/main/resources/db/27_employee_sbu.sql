-- Schema migration for employees; applies the columns or constraints declared below.
ALTER TABLE employees
    ADD COLUMN sbu VARCHAR(100);
