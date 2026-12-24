-- Optional, repeatable demo data for local development.
-- These rows are placeholders only; referenced files are not created.
START TRANSACTION;

INSERT INTO units (unit_code, unit_name, description)
SELECT 'DEMO-OPS', 'Demo Operations Unit', 'Placeholder unit for local development'
WHERE NOT EXISTS (SELECT 1 FROM units WHERE unit_code = 'DEMO-OPS');

INSERT INTO units (unit_code, unit_name)
SELECT seed.unit_code, seed.unit_name
FROM (
    SELECT 'BLR' AS unit_code, 'Bengaluru' AS unit_name
    UNION ALL SELECT 'GZB', 'Ghaziabad'
    UNION ALL SELECT 'PUN', 'Pune'
    UNION ALL SELECT 'MPT', 'Machilipatnam'
    UNION ALL SELECT 'PNK', 'Panchkula'
    UNION ALL SELECT 'CHN', 'Chennai'
    UNION ALL SELECT 'KTD', 'Kotdwar'
    UNION ALL SELECT 'HYD', 'Hyderabad'
    UNION ALL SELECT 'NVM', 'Navi Mumbai'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM units existing WHERE existing.unit_code = seed.unit_code
);

INSERT INTO sbu (unit_id, sbu_code, sbu_name, description)
SELECT u.id, 'DEMO-SBU', 'Demo SBU', 'Placeholder SBU for local development'
FROM units u
WHERE u.unit_code = 'DEMO-OPS'
  AND NOT EXISTS (
      SELECT 1 FROM sbu s WHERE s.unit_id = u.id AND s.sbu_name = 'Demo SBU'
  );

INSERT INTO employees (
    employee_number, employee_name, sbu_id, designation,
    email, personal_email, joining_date, status
)
SELECT
    990000001, 'Demo Employee', s.id, 'Engineer',
    'demo.employee@example.invalid', 'demo.employee@example.invalid',
    '2020-01-15', 'ACTIVE'
FROM sbu s
JOIN units u ON u.id = s.unit_id
WHERE u.unit_code = 'DEMO-OPS' AND s.sbu_name = 'Demo SBU'
  AND NOT EXISTS (SELECT 1 FROM employees WHERE employee_number = 990000001);

INSERT INTO users (username, password, employee_id, email, status)
SELECT
    'demo.seed.user', 'NOT-A-REAL-PASSWORD', 990000001,
    'demo.user@example.invalid', 'INACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'demo.seed.user');

INSERT INTO roles (role_name, description)
SELECT 'ADMIN', 'Administrator role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'ADMIN');
INSERT INTO roles (role_name, description)
SELECT 'PROGRAM_COORDINATOR', 'Program coordinator role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'PROGRAM_COORDINATOR');
INSERT INTO roles (role_name, description)
SELECT 'FACULTY', 'Faculty role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'FACULTY');
INSERT INTO roles (role_name, description)
SELECT 'HALL_MANAGER', 'Hall manager role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'HALL_MANAGER');
INSERT INTO roles (role_name, description)
SELECT 'EMPLOYEE', 'Employee role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'EMPLOYEE');
INSERT INTO roles (role_name, description)
SELECT 'VIEWER', 'Read-only viewer role'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE role_name = 'VIEWER');

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM users u
JOIN roles r ON r.role_name = 'EMPLOYEE'
WHERE u.username = 'demo.seed.user'
  AND NOT EXISTS (
      SELECT 1 FROM user_roles ur WHERE ur.user_id = u.id AND ur.role_id = r.id
  );

INSERT INTO training_master (training_code, training_name, program_type, is_active)
SELECT 'DEMO-CERTIFICATION', 'Demo Certification Training', 'Certification', TRUE
WHERE NOT EXISTS (
    SELECT 1 FROM training_master WHERE training_code = 'DEMO-CERTIFICATION'
);

INSERT INTO programs (
    batch_number, program_code, program_name, start_date, end_date,
    num_days, total_hours, description, status, created_by, training_id
)
SELECT
    'DEMO-BATCH-2026', 'DEMO-PROGRAM-001', 'Demo Quality Training',
    '2026-12-01', '2026-12-05', 5, 30.00,
    'Placeholder program for local development', 'ONGOING', u.id, tm.training_id
FROM training_master tm
LEFT JOIN users u ON u.username = 'demo.seed.user'
WHERE tm.training_code = 'DEMO-CERTIFICATION'
  AND NOT EXISTS (SELECT 1 FROM programs WHERE program_code = 'DEMO-PROGRAM-001');

INSERT INTO program_settings (
    program_id, max_participants, min_participants, allow_repeat, is_active, notes
)
SELECT p.id, 20, 1, FALSE, TRUE, 'Demo-only program settings'
FROM programs p
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (SELECT 1 FROM program_settings WHERE program_id = p.id);

INSERT INTO faculty (
    faculty_name, designation, organization, email, phone, faculty_type, status
)
SELECT
    'Demo Faculty', 'Senior Trainer', 'Demo Institute',
    'demo.faculty@example.invalid', '0000000000', 'EXTERNAL', 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM faculty WHERE email = 'demo.faculty@example.invalid'
);

INSERT INTO program_faculty (program_id, faculty_id, faculty_role)
SELECT p.id, f.id, 'FACULTY'
FROM programs p
JOIN faculty f ON f.email = 'demo.faculty@example.invalid'
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM program_faculty pf
      WHERE pf.program_id = p.id AND pf.faculty_id = f.id
  );

INSERT INTO halls (hall_name, location, capacity, facilities, status)
SELECT 'DEMO-HALL-01', 'Demo Building', 30, 'Projector, whiteboard', 'AVAILABLE'
WHERE NOT EXISTS (SELECT 1 FROM halls WHERE hall_name = 'DEMO-HALL-01');

INSERT INTO program_halls (program_id, hall_id, from_date, to_date, start_time, end_time)
SELECT p.id, h.id, '2026-12-01', '2026-12-05', '09:00:00', '16:00:00'
FROM programs p
JOIN halls h ON h.hall_name = 'DEMO-HALL-01'
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM program_halls ph
      WHERE ph.program_id = p.id AND ph.hall_id = h.id
        AND ph.from_date = '2026-12-01'
  );

INSERT INTO nominations (program_id, employee_id, nomination_date, status, remarks)
SELECT p.id, e.employee_number, '2026-11-20', 'NOMINATED', 'DEMO SEED DATA'
FROM programs p
JOIN employees e ON e.employee_number = 990000001
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM nominations n
      WHERE n.program_id = p.id AND n.employee_id = e.employee_number
        AND n.remarks = 'DEMO SEED DATA'
  );

INSERT INTO attendance (program_id, employee_id, attendance_date, status, hours, remarks)
SELECT p.id, e.employee_number, '2026-12-03', 'PRESENT', 6.00, 'DEMO SEED DATA'
FROM programs p
JOIN employees e ON e.employee_number = 990000001
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM attendance a
      WHERE a.program_id = p.id AND a.employee_id = e.employee_number
        AND a.attendance_date = '2026-12-03'
  );

INSERT INTO feedback (program_id, employee_id, rating, comments, feedback_date)
SELECT p.id, e.employee_number, 5, 'DEMO SEED DATA - sample feedback only', '2026-12-03'
FROM programs p
JOIN employees e ON e.employee_number = 990000001
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM feedback f
      WHERE f.program_id = p.id AND f.employee_id = e.employee_number
        AND f.comments = 'DEMO SEED DATA - sample feedback only'
  );

INSERT INTO tests (program_id, test_type, total_marks, passing_marks, description)
SELECT p.id, 'PRE_TEST', 100, 60, 'Demo pre-training assessment'
FROM programs p
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM tests t WHERE t.program_id = p.id AND t.test_type = 'PRE_TEST'
  );
INSERT INTO tests (program_id, test_type, total_marks, passing_marks, description)
SELECT p.id, 'POST_TEST', 100, 60, 'Demo post-training assessment'
FROM programs p
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM tests t WHERE t.program_id = p.id AND t.test_type = 'POST_TEST'
  );

INSERT INTO test_results (test_id, employee_id, marks_obtained, percentage, result, attempt_date)
SELECT t.id, e.employee_number, 55, 55.00, 'FAIL', '2026-12-01'
FROM tests t
JOIN programs p ON p.id = t.program_id
JOIN employees e ON e.employee_number = 990000001
WHERE p.program_code = 'DEMO-PROGRAM-001' AND t.test_type = 'PRE_TEST'
  AND NOT EXISTS (
      SELECT 1 FROM test_results tr
      WHERE tr.test_id = t.id AND tr.employee_id = e.employee_number
  );
INSERT INTO test_results (test_id, employee_id, marks_obtained, percentage, result, attempt_date)
SELECT t.id, e.employee_number, 88, 88.00, 'PASS', '2026-12-05'
FROM tests t
JOIN programs p ON p.id = t.program_id
JOIN employees e ON e.employee_number = 990000001
WHERE p.program_code = 'DEMO-PROGRAM-001' AND t.test_type = 'POST_TEST'
  AND NOT EXISTS (
      SELECT 1 FROM test_results tr
      WHERE tr.test_id = t.id AND tr.employee_id = e.employee_number
  );

INSERT INTO documents (program_id, file_name, file_path, file_type, uploaded_by)
SELECT p.id, 'DEMO-agenda.pdf', '/demo/programs/DEMO-PROGRAM-001/agenda.pdf',
       'application/pdf', u.id
FROM programs p
LEFT JOIN users u ON u.username = 'demo.seed.user'
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM documents
      WHERE file_path = '/demo/programs/DEMO-PROGRAM-001/agenda.pdf'
  );

INSERT INTO program_folders (program_id, folder_path)
SELECT p.id, '/demo/programs/DEMO-PROGRAM-001'
FROM programs p
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (SELECT 1 FROM program_folders WHERE program_id = p.id);

INSERT INTO reports (report_name, report_type, program_id, file_path, generated_by)
SELECT
    'DEMO - Quality Training Summary', 'PROGRAM_SUMMARY', p.id,
    '/demo/reports/DEMO-PROGRAM-001-summary.pdf', u.id
FROM programs p
LEFT JOIN users u ON u.username = 'demo.seed.user'
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM reports WHERE report_name = 'DEMO - Quality Training Summary'
  );

INSERT INTO backup_history (backup_path, file_size, created_by, status, remarks)
SELECT
    '/demo/backups/demo-backup.sql', 0, u.id, 'DEMO',
    'Placeholder only; no backup file was created'
FROM users u
WHERE u.username = 'demo.seed.user'
  AND NOT EXISTS (
      SELECT 1 FROM backup_history
      WHERE remarks = 'Placeholder only; no backup file was created'
  );

INSERT INTO application_settings (scope, settings_json)
SELECT 'demo.seed', '{"demo":true,"note":"Placeholder settings for local development"}'
WHERE NOT EXISTS (SELECT 1 FROM application_settings WHERE scope = 'demo.seed');

INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, 'DASHBOARD_VIEW'
FROM roles r
WHERE r.role_name = 'EMPLOYEE'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_code = 'DASHBOARD_VIEW'
  );
INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, 'PROGRAM_VIEW'
FROM roles r
WHERE r.role_name = 'EMPLOYEE'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_code = 'PROGRAM_VIEW'
  );

INSERT INTO program_eligible_designations (program_id, designation)
SELECT p.id, 'Engineer'
FROM programs p
WHERE p.program_code = 'DEMO-PROGRAM-001'
  AND NOT EXISTS (
      SELECT 1 FROM program_eligible_designations ped
      WHERE ped.program_id = p.id AND ped.designation = 'Engineer'
  );

COMMIT;
