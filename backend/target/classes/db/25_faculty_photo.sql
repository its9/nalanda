-- Apply only to existing installations whose faculty table predates photo columns in 10_faculty.sql.
ALTER TABLE faculty ADD COLUMN photo_data MEDIUMBLOB;
ALTER TABLE faculty ADD COLUMN photo_content_type VARCHAR(100);
