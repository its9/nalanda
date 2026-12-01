-- Schema migration for employees; applies the columns or constraints declared below.
ALTER TABLE employees
    ADD COLUMN bel_email VARCHAR(100),
    ADD COLUMN personal_email VARCHAR(100);

UPDATE employees
SET bel_email = CASE
        WHEN bel_email IS NULL AND RIGHT(LOWER(TRIM(email)), 10) = '@bel.co.in' THEN TRIM(email)
        ELSE bel_email
    END,
    personal_email = CASE
        WHEN personal_email IS NULL
             AND email IS NOT NULL
             AND RIGHT(LOWER(TRIM(email)), 10) <> '@bel.co.in' THEN TRIM(email)
        ELSE personal_email
    END
WHERE email IS NOT NULL;
