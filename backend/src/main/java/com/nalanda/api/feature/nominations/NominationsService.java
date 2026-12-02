package com.nalanda.api.feature.nominations;


/* Business workflows for the nominations feature; coordinates persistence and related services. */
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.time.LocalDate;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;

@Service
public class NominationsService {

    private final JdbcTemplate jdbc;

    public NominationsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public NominationListResponse list() {
        List<NominationResponse> items = jdbc.query("SELECT n.id, n.program_id, n.employee_id, n.status, n.remarks, n.nomination_date, e.employee_number, e.employee_name, p.program_name FROM nominations n JOIN employees e ON e.employee_number = n.employee_id JOIN programs p ON p.id = n.program_id ORDER BY n.id",
                (result, row) -> new NominationResponse(result.getLong("id"), result.getLong("program_id"),
                        result.getString("employee_id"), result.getString("status"), result.getString("remarks"),
                        result.getString("employee_number"), result.getString("employee_name"),
                        result.getString("program_name"), result.getDate("nomination_date").toLocalDate()));
        return new NominationListResponse(items, items.size());
    }

    public long reportCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM nominations", Long.class);
    }

    public NominationResponse get(Long id) {
        List<NominationResponse> items = jdbc.query("SELECT n.id, n.program_id, n.employee_id, n.status, n.remarks, n.nomination_date, e.employee_number, e.employee_name, p.program_name FROM nominations n JOIN employees e ON e.employee_number = n.employee_id JOIN programs p ON p.id = n.program_id WHERE n.id = ?",
                (result, row) -> new NominationResponse(result.getLong("id"), result.getLong("program_id"),
                        result.getString("employee_id"), result.getString("status"), result.getString("remarks"),
                        result.getString("employee_number"), result.getString("employee_name"),
                        result.getString("program_name"), result.getDate("nomination_date").toLocalDate()), id);
        if (items.isEmpty()) {
            throw new ResourceNotFoundException("Nomination not found: " + id);
        }
        return items.get(0);
    }

    public PreviousAttendanceResponse previousAttendance(Long programId, String employeeId) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM programs WHERE id = ?", Integer.class, programId) == 0) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE employee_number = ?", Integer.class, employeeId) == 0) {
            throw new ResourceNotFoundException("Employee not found: " + employeeId);
        }

        int previousYear = LocalDate.now().getYear() - 1;
        LocalDate yearStart = LocalDate.of(previousYear, 1, 1);
        LocalDate nextYearStart = LocalDate.of(previousYear + 1, 1, 1);
        Boolean attended = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM attendance a
                    JOIN programs attended_program ON attended_program.id = a.program_id
                    JOIN programs selected_program ON selected_program.id = ?
                    WHERE a.employee_id = ?
                      AND LOWER(TRIM(attended_program.program_name)) = LOWER(TRIM(selected_program.program_name))
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                      AND a.attendance_date >= ?
                      AND a.attendance_date < ?
                )
                """, Boolean.class, programId, employeeId,
                java.sql.Date.valueOf(yearStart), java.sql.Date.valueOf(nextYearStart));
        boolean alreadyAttended = Boolean.TRUE.equals(attended);
        String message = alreadyAttended
                ? "This employee already attended this program in " + previousYear + "."
                : null;
        return new PreviousAttendanceResponse(alreadyAttended, message);
    }

    public EligibleNominationEmployeesResponse eligibleEmployees(Long programId) {
        Integer programCount = jdbc.queryForObject("SELECT COUNT(*) FROM programs WHERE id = ?",
                Integer.class, programId);
        if (programCount == null || programCount == 0) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }

        int previousYear = LocalDate.now().getYear() - 1;
        java.sql.Date previousYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1));
        java.sql.Date currentYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1));
        List<String> employeeIds = jdbc.query("""
                SELECT e.employee_number
                FROM employees e
                JOIN programs selected_program ON selected_program.id = ?
                WHERE NOT EXISTS (
                    SELECT 1
                    FROM attendance a
                    JOIN programs attended_program ON attended_program.id = a.program_id
                    WHERE a.employee_id = e.employee_number
                      AND LOWER(TRIM(attended_program.program_name)) = LOWER(TRIM(selected_program.program_name))
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                      AND a.attendance_date >= ?
                      AND a.attendance_date < ?
                )
                  AND NOT EXISTS (
                    SELECT 1
                    FROM attendance other_attendance
                    WHERE other_attendance.employee_id = e.employee_number
                      AND other_attendance.program_id <> selected_program.id
                      AND selected_program.start_date IS NOT NULL
                      AND selected_program.end_date IS NOT NULL
                      AND other_attendance.attendance_date BETWEEN selected_program.start_date AND selected_program.end_date
                )
                  AND (
                    NOT EXISTS (
                        SELECT 1
                        FROM program_eligible_designations restriction
                        WHERE restriction.program_id = selected_program.id
                    )
                    OR EXISTS (
                        SELECT 1
                        FROM program_eligible_designations restriction
                        WHERE restriction.program_id = selected_program.id
                          AND UPPER(TRIM(restriction.designation)) = UPPER(TRIM(e.designation))
                    )
                )
                  AND NOT EXISTS (
                    SELECT 1
                    FROM nominations existing
                    WHERE existing.program_id = selected_program.id
                      AND existing.employee_id = e.employee_number
                    AND UPPER(TRIM(existing.status)) <> 'CANCELLED'
                )
                ORDER BY e.employee_number
                """, (result, row) -> result.getString("employee_number"), programId,
                previousYearStart, currentYearStart);
        Map<String, Integer> attendanceYears = jdbc.<Map.Entry<String, Integer>>query("""
                SELECT a.employee_id, MAX(YEAR(a.attendance_date)) AS attendance_year
                FROM attendance a
                JOIN programs attended_program ON attended_program.id = a.program_id
                JOIN programs selected_program ON selected_program.id = ?
                WHERE LOWER(TRIM(attended_program.program_name)) = LOWER(TRIM(selected_program.program_name))
                  AND UPPER(TRIM(a.status)) = 'PRESENT'
                  AND a.attendance_date >= ?
                  AND a.attendance_date < ?
                GROUP BY a.employee_id
                """, (result, row) -> Map.entry(result.getString("employee_id"), result.getInt("attendance_year")),
                programId, previousYearStart, currentYearStart)
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<String> eligibleEmployeeIds = new HashSet<>(employeeIds);
        List<NominationEmployeeEligibility> employees = jdbc.query("""
                SELECT e.employee_number, e.employee_name, e.designation, u.unit_name
                FROM employees e
                JOIN units u ON u.id = e.unit_id
                ORDER BY e.employee_number
                """, (result, row) -> {
                    String employeeId = result.getString("employee_number");
                    return new NominationEmployeeEligibility(
                            employeeId,
                            result.getString("employee_name"),
                            result.getString("unit_name"),
                            result.getString("designation"),
                            eligibleEmployeeIds.contains(employeeId),
                            attendanceYears.get(employeeId));
                });
        return new EligibleNominationEmployeesResponse(employeeIds, employeeIds.size(), employees);
    }

    public NominationResponse create(NominationRequest request) {
        if (hasActiveNomination(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " already has an active nomination for this program");
        }
        if (hasPreviouslyAttended(request.programId(), request.employeeId())) {
            int previousYear = LocalDate.now().getYear() - 1;
            throw new ConflictException("Employee " + request.employeeId()
                    + " attended this program in " + previousYear
                    + " and is not eligible for nomination in " + LocalDate.now().getYear());
        }
        if (hasConflictingAttendance(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " has attendance in another program during this program's dates");
        }
        if (!hasEligibleDesignation(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " does not have a designation eligible for this program");
        }
        jdbc.update("INSERT INTO nominations (program_id, employee_id, nomination_date, status, remarks) VALUES (?, ?, ?, ?, ?)",
                request.programId(), request.employeeId(), LocalDate.now(), "PENDING", request.remarks());
        return get(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class));
    }

    private boolean hasActiveNomination(Long programId, String employeeId) {
        Boolean active = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM nominations existing
                    WHERE existing.program_id = ?
                      AND existing.employee_id = ?
                      AND UPPER(TRIM(existing.status)) <> 'CANCELLED'
                )
                """, Boolean.class, programId, employeeId);
        return Boolean.TRUE.equals(active);
    }

    private boolean hasPreviouslyAttended(Long programId, String employeeId) {
        int previousYear = LocalDate.now().getYear() - 1;
        LocalDate yearStart = LocalDate.of(previousYear, 1, 1);
        LocalDate nextYearStart = LocalDate.of(previousYear + 1, 1, 1);
        Boolean attended = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM attendance a
                    JOIN programs attended_program ON attended_program.id = a.program_id
                    JOIN programs selected_program ON selected_program.id = ?
                    WHERE a.employee_id = ?
                      AND LOWER(TRIM(attended_program.program_name)) = LOWER(TRIM(selected_program.program_name))
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                      AND a.attendance_date >= ?
                      AND a.attendance_date < ?
                )
                """, Boolean.class, programId, employeeId,
                java.sql.Date.valueOf(yearStart), java.sql.Date.valueOf(nextYearStart));
        return Boolean.TRUE.equals(attended);
    }

    private boolean hasConflictingAttendance(Long programId, String employeeId) {
        Boolean attendingAnotherProgram = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM attendance other_attendance
                    JOIN programs selected_program ON selected_program.id = ?
                    WHERE other_attendance.employee_id = ?
                      AND other_attendance.program_id <> selected_program.id
                      AND selected_program.start_date IS NOT NULL
                      AND selected_program.end_date IS NOT NULL
                      AND other_attendance.attendance_date BETWEEN selected_program.start_date AND selected_program.end_date
                )
                """, Boolean.class, programId, employeeId);
        return Boolean.TRUE.equals(attendingAnotherProgram);
    }

    private boolean hasEligibleDesignation(Long programId, String employeeId) {
        Boolean eligible = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM programs selected_program
                    JOIN employees e ON e.employee_number = ?
                    WHERE selected_program.id = ?
                      AND (
                        NOT EXISTS (
                            SELECT 1
                            FROM program_eligible_designations restriction
                            WHERE restriction.program_id = selected_program.id
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM program_eligible_designations restriction
                            WHERE restriction.program_id = selected_program.id
                              AND UPPER(TRIM(restriction.designation)) = UPPER(TRIM(e.designation))
                        )
                      )
                )
                """, Boolean.class, employeeId, programId);
        return Boolean.TRUE.equals(eligible);
    }

    public NominationResponse update(Long id, NominationRequest request) {
        NominationResponse current = get(id);
        validateStatusTransition(current.status(), request.status());
        jdbc.update("UPDATE nominations SET program_id = ?, employee_id = ?, status = ?, remarks = ? WHERE id = ?",
                request.programId(), request.employeeId(), normalizeStatus(request.status()), request.remarks(), id);
        return get(id);
    }

    public void delete(Long id) {
        if (jdbc.update("DELETE FROM nominations WHERE id = ?", id) == 0) {
            throw new ResourceNotFoundException("Nomination not found: " + id);
        }
    }

    public NominationResponse decide(Long id, String status) {
        NominationResponse current = get(id);
        validateStatusTransition(current.status(), status);
        jdbc.update("UPDATE nominations SET status = ? WHERE id = ?", normalizeStatus(status), id);
        return get(id);
    }

    private void validateStatusTransition(String current, String next) {
        if (!"PENDING".equalsIgnoreCase(current)) {
            throw new IllegalStateException("Only pending nominations can be approved or cancelled");
        }
        if (!"APPROVED".equalsIgnoreCase(next) && !"CANCELLED".equalsIgnoreCase(next)) {
            throw new IllegalArgumentException("Nomination status can only be APPROVED or CANCELLED");
        }
    }

    private String normalizeStatus(String status) {
        return status == null ? "" : status.trim().toUpperCase();
    }

    public NominationBulkResponse bulk(List<NominationRequest> requests) {
        if (requests == null) {
            return new NominationBulkResponse(0, "No nominations supplied");
        }
        requests.forEach(this::create);
        return new NominationBulkResponse(requests.size(), "Nominations created");
    }

    public NominationListResponse byProgram(Long programId) {
        return listBy("program_id", programId);
    }

    public int countByProgram(Long programId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM nominations WHERE program_id = ?", Integer.class, programId);
    }

    public NominationListResponse byEmployee(String employeeId) {
        return listBy("employee_id", employeeId);
    }

    public NominationBulkResponse importFile(MultipartFile file, Long programId) {
        if (file == null || file.isEmpty()) return new NominationBulkResponse(0, "No nomination file was uploaded");
        if (programId == null) return new NominationBulkResponse(0, "A program is required for the employee list");
        Set<String> eligibleEmployeeIds = new HashSet<>(eligibleEmployees(programId).employeeIds());
        Set<String> importedEmployeeIds = new HashSet<>();
        int created = 0;
        try (var workbook = WorkbookFactory.create(file.getInputStream())) {
            var sheet = workbook.getSheetAt(0);
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                var row = sheet.getRow(rowIndex);
                if (row == null || row.getCell(0) == null) continue;
                String employeeNumber = row.getCell(0).toString().trim();
                if (employeeNumber.isBlank()) continue;
                if (!eligibleEmployeeIds.contains(employeeNumber) || !importedEmployeeIds.add(employeeNumber)) continue;
                created += jdbc.update("INSERT IGNORE INTO nominations (program_id, employee_id, nomination_date, status) VALUES (?, ?, CURRENT_DATE, 'PENDING')",
                        programId, employeeNumber);
            }
            return new NominationBulkResponse(created, "Employee nominations imported");
        } catch (Exception exception) {
            throw new IllegalArgumentException("Employee list could not be read", exception);
        }
    }

    public byte[] export() {
        StringBuilder csv = new StringBuilder("id,programId,employeeId,status,remarks\n");
        list().items().forEach(nomination -> csv.append(nomination.id()).append(',').append(nomination.programId()).append(',')
                .append(nomination.employeeId()).append(',').append(nomination.status()).append(',')
                .append(nomination.remarks() == null ? "" : nomination.remarks()).append('\n'));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] template() {
        return "programId,employeeId,status,remarks\n101,1001,PENDING,Optional remarks\n"
                .getBytes(StandardCharsets.UTF_8);
    }

    private NominationListResponse filter(java.util.function.Predicate<NominationResponse> predicate) {
        List<NominationResponse> items = list().items().stream().filter(predicate).toList();
        return new NominationListResponse(items, items.size());
    }

    private NominationListResponse listBy(String column, Object value) {
        return filter(nomination -> (column.equals("program_id")
                ? nomination.programId().equals(value)
                : nomination.employeeId().equals(value)));
    }

    private NominationResponse toResponse(Long id, NominationRequest request) {
        return new NominationResponse(id, request.programId(), request.employeeId(), request.status(), request.remarks(), null, null, null, null);
    }
}