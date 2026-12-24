# Nalanda Backend API

Spring Boot foundation for the Nalanda training management platform.

## Run

```bash
mvn spring-boot:run
```

The API is available under `http://localhost:8080/api`.

## MySQL schema

The supplied database design is split into ordered SQL files under `src/main/resources/db/`. These create tables and apply schema migrations without creating default records.

MySQL connection settings are available in `application.yml` and `application-mysql.yml`, and read from `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. The default backend profile connects to MySQL. Start with MySQL enabled explicitly using:

```bash
DB_USERNAME=root DB_PASSWORD= mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

The backend uses a separate database named `nalanda_training_management` by default; it does not point at the old `bel_training_management` database. Create the new database and apply its schema scripts with:

```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS nalanda_training_management"
{
	for file in src/main/resources/db/*.sql; do
		case "$file" in *25_faculty_photo.sql|*27_employee_sbu.sql|*29_employee_number_primary_key.sql|*31_nominations_allow_cancelled_renomination.sql|*32_employee_department_to_sbu.sql|*33_employee_sbu_reference.sql|*34_drop_departments.sql) continue ;; esac
		cat "$file"
		printf '\n'
	done
} | mysql -u root -p nalanda_training_management
```

Set `DB_URL` only when intentionally connecting to a different database. The ordered schema scripts are the source of truth for database creation and upgrades.
Skip `25_faculty_photo.sql` for fresh databases because `10_faculty.sql` already creates those photo columns; that migration is only for older databases missing them.
If schema loading stops partway through, resume from the first unapplied script instead of rerunning the full loop against tables that already exist.

To copy rows from the old database after the new schema is loaded, first ensure the target tables are empty and back up the source. This copies data only and leaves `bel_training_management` unchanged:

```bash
set -o pipefail
mysqldump -u root -p --single-transaction --no-create-info --skip-triggers --skip-add-locks --complete-insert bel_training_management \
	| mysql -u root -p --init-command="SET FOREIGN_KEY_CHECKS=0" nalanda_training_management
```

The command prompts for the MySQL password for both connections. If the source and target schemas differ, resolve the schema mismatch before importing.

### Optional local demo data

After creating the schema, optionally insert repeatable placeholder rows across all tables with:

```bash
mysql -u root -p nalanda_training_management < src/main/resources/demo-data.sql
```

The script does not delete or update existing rows and can be run again safely. It creates an inactive demo user; development-mode authentication is stubbed and does not validate this record's password. The referenced document, report, backup, and folder paths are placeholders and no files are created. Do not apply demo data to a production database.

Database access uses Hibernate through JPA `EntityManager` native queries, preserving the existing SQL operations. All 25 schema tables have separate entity mappings in `com.nalanda.api.entity`; DTOs and feature services remain in their feature packages. Hibernate schema generation is disabled so deployments continue to use the SQL scripts in `src/main/resources/db/`.

Employee records have separate BEL and personal email fields. Run `26_employee_emails.sql` once on an existing database before restarting the API; it adds the fields and classifies existing employee emails by whether they end in `@bel.co.in`. Fresh databases receive the migration when the ordered SQL files are applied.
Run `35_unique_employee_bel_email.sql` once on an existing database to enforce BEL email uniqueness. Resolve any existing duplicate BEL emails before applying it; MySQL's case-insensitive column collation also prevents duplicates that differ only by letter case.

Employee records require an SBU value. Run `27_employee_sbu.sql` once on an existing database if the `sbu` column is not already present.

Employees reference an SBU record, which belongs to a Unit; the Unit is derived from that SBU. Department management and the `departments` table are no longer part of the current schema. For a legacy database, back it up, apply `27_employee_sbu.sql` if the legacy SBU text column is missing, then apply `32_employee_department_to_sbu.sql` and `33_employee_sbu_reference.sql` once each to migrate employee references before applying `34_drop_departments.sql`. The employee migrations preserve SBU names and replace the old employee department/unit/text fields with `employees.sbu_id`. Fresh databases already use the SBU reference directly and do not need these migrations.

Employee numbers are stored as `BIGINT UNSIGNED` and are the employees table's primary key. Numeric storage does not preserve leading zeros. For an existing database, back it up and apply `29_employee_number_primary_key.sql` once before deploying this version. The migration converts employee references in users, nominations, attendance, feedback, and test results, then removes `employees.id`; deploy the backend and frontend together because employee API paths now use employee numbers. Do not run this migration against a fresh schema.

Programs can optionally restrict nominations to selected employee designations. Apply `30_program_eligible_designations.sql` once to an existing database before deploying this version; leaving the designation list empty keeps all employees eligible.

Cancelled nominations remain in the history and employees can be nominated again for the same program. Apply `31_nominations_allow_cancelled_renomination.sql` once to an existing database before deploying this version; fresh databases receive the updated constraint from `14_nominations.sql`.

## Feature-based structure

API controllers, services, repositories, DTOs, and tests are organized under `src/main/java/com/nalanda/api/feature`. JPA entity mappings live separately under `src/main/java/com/nalanda/api/entity`:

```text
com/nalanda/api/
├── entity/
│   ├── EmployeeEntity.java
│   └── ...
└── feature/
    ├── employees/
    │   ├── EmployeesController.java
    │   ├── EmployeesService.java
    │   └── EmployeesRepository.java
    ├── programs/
    ├── attendance/
    └── nominations/
```

Add a module's controller, service, repository, DTOs, and tests inside that module's feature folder. Keep persistence entities in the separate `entity/` package. Shared error handling and response types belong in `common/`.

The application follows MVC for REST APIs:

- `Controller`: maps HTTP requests and delegates to the service.
- `Service`: contains feature business logic and coordinates repositories.
- `Model`: contains request/response DTOs; JPA entities live in the separate `entity/` package.
- `Repository`: contains persistence access for the feature.
- `common/`: contains cross-feature error handling and shared response types.

## Initial endpoints

- `GET /api/system/health`
- `POST /api/auth/login`
- `POST /api/auth/logout`
- `POST /api/auth/refresh`
- `POST /api/auth/forgot-password`
- `POST /api/auth/reset-password`
- `GET /api/auth/me`
- `PUT /api/auth/change-password`
- `GET /api/dashboard/summary`
- `GET /api/dashboard/programs`
- `GET /api/dashboard/certifications`
- `GET /api/dashboard/certifications/details`
- `POST /api/dashboard/certifications/import` (CSV, XLS, XLSX; all programs in one file)
- `GET /api/dashboard/certifications/export?format=csv|xlsx` (all programs)
- `GET /api/dashboard/certifications/template?format=csv|xlsx`
- `POST /api/dashboard/certifications/programs/{programId}/employees`
- `POST /api/dashboard/certifications/programs/{programId}/employees/import` (CSV, XLS, XLSX)
- `GET /api/dashboard/certifications/programs/{programId}/employees/export?format=csv|xlsx`
- `GET /api/dashboard/certifications/template?format=csv|xlsx`
- `GET /api/dashboard/attendance`
- `GET /api/dashboard/nominations`
- `GET /api/dashboard/employees`
- `GET /api/dashboard/faculty`
- `GET /api/dashboard/halls`
- `GET /api/dashboard/training-hours`
- `GET /api/dashboard/mandays`
- `GET /api/dashboard/monthly`
- `GET /api/dashboard/yearly`
- `GET /api/employees`
- `GET /api/employees/{employeeId}`
- `POST /api/employees`
- `PUT /api/employees/{employeeId}`
- `DELETE /api/employees/{employeeId}`
- `GET /api/employees/search?name=Arun`
- `GET /api/employees/search?employeeId=EMP1001`
- `GET /api/employees?sbu=QUALITY`
- `GET /api/employees?unit=QUALITY`
- `GET /api/employees/{employeeId}/programs`
- `GET /api/employees/{employeeId}/nominations`
- `GET /api/employees/{employeeId}/attendance`
- `GET /api/employees/{employeeId}/certificates`
- `GET /api/employees/{employeeId}/training-history`
- `POST /api/employees/import`
- `GET /api/employees/export`
- `GET /api/employees/template`
- `GET /api/sbus`
- `GET /api/sbus/{id}`
- `POST /api/sbus`
- `PUT /api/sbus/{id}`
- `DELETE /api/sbus/{id}`
- `GET /api/wings`
- `GET /api/wings/{id}`
- `POST /api/wings`
- `PUT /api/wings/{id}`
- `DELETE /api/wings/{id}`
- `GET /api/programs`
- `GET /api/programs/{id}`
- `POST /api/programs`
- `PUT /api/programs/{id}`
- `DELETE /api/programs/{id}`
- `GET /api/programs/search?name=Quality`
- `GET /api/programs?wing=QUALITY&type=INTERNAL&status=ONGOING&year=2026&month=9`
- `GET /api/programs/types`
- `GET /api/programs/{id}/participants`
- `GET /api/programs/{id}/nominations`
- `GET /api/programs/{id}/attendance`
- `GET /api/programs/{id}/faculty`
- `GET /api/programs/{id}/documents`
- `GET /api/programs/{id}/feedback`
- `GET /api/programs/{id}/report`
- `PUT /api/programs/{id}/start`
- `PUT /api/programs/{id}/complete`
- `PUT /api/programs/{id}/cancel`
- `PUT /api/programs/{id}/postpone`
- `GET /api/training-master`
- `POST /api/training-master`
- `PUT /api/training-master/{id}`
- `DELETE /api/training-master/{id}`
- `GET /api/employees`
- `GET /api/wings`
- `GET /api/programs`
- `GET /api/nominations`
- `GET /api/attendance`
- `GET /api/faculty`
- `GET /api/halls`
- `GET /api/reports`
- `GET /api/documents`
- `GET /api/feedback`
- `GET /api/users`
- `GET /api/roles`
- `GET /api/permissions`
- `GET /api/settings`
- `GET /api/backup`
- `GET /api/audit`
- `GET /api/notifications`
- `GET /api/docs`
- `GET /api/swagger-ui.html`

Program Type is stored directly on each Training Master record; Programs inherit it from their selected Training Master record. Existing Training Master values previously stored through a Program Type relationship are not automatically copied into the new text column and must be entered on the Training Master records. Program filtering, feedback, and certification reports use the selected Training Master type.

Program lifecycle statuses (including Planned, Upcoming, and Ongoing) remain available in Program Settings. To remove the obsolete status column from Program Type records, back up the database and apply `migrations/37_remove_program_type_status.sql` once from the `backend` directory with `mysql -u <db-user> -p <database-name> < migrations/37_remove_program_type_status.sql`. This migration does not remove Program Status settings or program lifecycle statuses.

The obsolete `programs.program_type_id` column and its foreign key are no longer used. Back up the database, then apply `migrations/39_remove_legacy_program_type_id.sql` from the `backend` directory with `mysql -u <db-user> -p <database-name> < migrations/39_remove_legacy_program_type_id.sql`. Migration 38 is retained for existing migration histories; new deployments should apply migration 39 directly.

To record employees certified in a Certification program, back up the database, then apply `migrations/40_add_program_certifications.sql` from the `backend` directory. It creates storage for the program ID, employee ID, optional name for IDs not in the employee table, and certification date. If an employee ID exists in `employees`, the displayed name comes from that table.

Bulk certification files use one sheet with required `programName` and `employeeId` columns. The program name is matched case-insensitively after trimming whitespace. Employee name and date columns are ignored; imported rows are dated with the current date. Bulk imports add or update only the rows provided and do not delete records omitted from the file.

Authentication currently runs in development mode. JWTs are signed and expire after the configured lifetime, but token revocation, persistent users, password storage, and password-reset delivery require a user repository and should be added before production deployment.