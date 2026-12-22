package com.nalanda.api.feature.nominations;

/* Business workflows for the nominations feature; coordinates persistence and related services. */
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.repository.NominationRepository;

@Service
public class NominationsService {

    private final JpaNativeQuery jdbc;
    private final NominationRepository nominationRepository;

    @Autowired
    public NominationsService(JpaNativeQuery jdbc, NominationRepository nominationRepository) {
        this.jdbc = jdbc;
        this.nominationRepository = nominationRepository;
    }

    NominationsService(JpaNativeQuery jdbc) {
        this(jdbc, null);
    }

    public NominationListResponse list() {
        List<NominationResponse> items = jdbc.query(
                "SELECT n.id, n.program_id, n.employee_id, n.status, n.remarks, n.nomination_date, e.employee_number, e.employee_name, p.program_name FROM nominations n JOIN employees e ON e.employee_number = n.employee_id JOIN programs p ON p.id = n.program_id ORDER BY n.id",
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
        List<NominationResponse> items = jdbc.query(
                "SELECT n.id, n.program_id, n.employee_id, n.status, n.remarks, n.nomination_date, e.employee_number, e.employee_name, p.program_name FROM nominations n JOIN employees e ON e.employee_number = n.employee_id JOIN programs p ON p.id = n.program_id WHERE n.id = ?",
                (result, row) -> new NominationResponse(result.getLong("id"), result.getLong("program_id"),
                        result.getString("employee_id"), result.getString("status"), result.getString("remarks"),
                        result.getString("employee_number"), result.getString("employee_name"),
                        result.getString("program_name"), result.getDate("nomination_date").toLocalDate()),
                id);
        if (items.isEmpty()) {
            throw new ResourceNotFoundException("Nomination not found: " + id);
        }
        return items.get(0);
    }

    public PreviousAttendanceResponse previousAttendance(Long programId, String employeeId) {
        Integer programCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM programs WHERE id = ?", Integer.class, programId);
        if (programCount == null || programCount == 0) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }

        Integer employeeCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE employee_number = ?", Integer.class, employeeId);
        if (employeeCount == null || employeeCount == 0) {
            throw new ResourceNotFoundException("Employee not found: " + employeeId);
        }

        Boolean attended = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM attendance a
                    JOIN programs previous_program ON previous_program.id = a.program_id
                    JOIN programs selected_program ON selected_program.id = ?
                    WHERE a.employee_id = ?
                      AND previous_program.training_id = selected_program.training_id
                      AND previous_program.id <> selected_program.id
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                      AND (
                          (selected_program.start_date IS NOT NULL AND
                              (previous_program.start_date < selected_program.start_date
                               OR (previous_program.start_date IS NULL
                                   AND previous_program.id < selected_program.id)))
                          OR (selected_program.start_date IS NULL
                              AND previous_program.id < selected_program.id)
                      )
                )
                """, Boolean.class, programId, employeeId);

        boolean alreadyAttended = Boolean.TRUE.equals(attended);
        String message = alreadyAttended
                ? "This employee has already attended this training in a previous batch."
                : null;
        return new PreviousAttendanceResponse(alreadyAttended, message);
    }

    public List<PreviousTrainingHistoryResponse> previousTrainingHistory(Long trainingId, Long currentProgramId) {
        return nominationRepository.findPreviousTrainingHistory(trainingId, currentProgramId).stream()
                .map(this::mapPreviousTrainingHistory)
                .toList();
    }

    private PreviousTrainingHistoryResponse mapPreviousTrainingHistory(Object[] row) {
        return new PreviousTrainingHistoryResponse(
                row[0] == null ? null : row[0].toString(),
                row[1] == null ? null : row[1].toString(),
                toLocalDate(row[2]),
                row[3] == null ? null : row[3].toString(),
                row[4] == null ? null : row[4].toString());
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null || value instanceof LocalDate) {
            return (LocalDate) value;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        throw new IllegalStateException("Unsupported attendance date type: " + value.getClass().getName());
    }

    public EligibleNominationEmployeesResponse eligibleEmployees(Long programId) {

        Integer programCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM programs WHERE id = ?",
                Integer.class,
                programId);

        if (programCount == null || programCount == 0) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }

        Long trainingId = jdbc.queryForObject(
                "SELECT training_id FROM programs WHERE id = ?",
                Long.class,
                programId);

        if (trainingId == null) {
            throw new IllegalArgumentException(
                    "Training ID is not assigned to this program.");
        }

        List<NominationEmployeeEligibility> employees = jdbc.query("""
                SELECT
                    e.employee_number,
                    e.employee_name,
                    e.designation,
                    u.unit_name,

                    (
                        SELECT MAX(YEAR(a.attendance_date))
                        FROM attendance a
                        JOIN programs previous_program
                            ON previous_program.id = a.program_id
                        WHERE a.employee_id = e.employee_number
                          AND previous_program.training_id = selected_program.training_id
                          AND previous_program.id <> selected_program.id
                          AND UPPER(TRIM(a.status)) = 'PRESENT'
                          AND (
                              (selected_program.start_date IS NOT NULL
                               AND previous_program.start_date < selected_program.start_date)
                              OR
                              (selected_program.start_date IS NULL
                               AND previous_program.id < selected_program.id)
                          )
                    ) AS attended_year,

                    (
                        SELECT YEAR(COALESCE(previous_program.start_date, previous_nomination.nomination_date))
                        FROM nominations previous_nomination
                        JOIN programs previous_program
                            ON previous_program.id = previous_nomination.program_id
                        WHERE previous_nomination.employee_id = e.employee_number
                          AND previous_program.training_id = selected_program.training_id
                          AND previous_program.id <> selected_program.id
                          AND (
                              (selected_program.start_date IS NOT NULL
                               AND previous_program.start_date < selected_program.start_date)
                              OR
                              (selected_program.start_date IS NULL
                               AND previous_program.id < selected_program.id)
                          )
                          AND NOT EXISTS (
                              SELECT 1
                              FROM attendance previous_attendance
                              WHERE previous_attendance.program_id = previous_program.id
                                AND previous_attendance.employee_id = e.employee_number
                                AND UPPER(TRIM(previous_attendance.status)) = 'PRESENT'
                          )
                        ORDER BY COALESCE(previous_program.start_date, previous_nomination.nomination_date) DESC,
                                 previous_nomination.id DESC
                        LIMIT 1
                    ) AS previous_nominated_year,

                    (
                        SELECT previous_program.batch_number
                        FROM nominations previous_nomination
                        JOIN programs previous_program
                            ON previous_program.id = previous_nomination.program_id
                        WHERE previous_nomination.employee_id = e.employee_number
                          AND previous_program.training_id = selected_program.training_id
                          AND previous_program.id <> selected_program.id
                          AND (
                              (selected_program.start_date IS NOT NULL
                               AND previous_program.start_date < selected_program.start_date)
                              OR
                              (selected_program.start_date IS NULL
                               AND previous_program.id < selected_program.id)
                          )
                          AND NOT EXISTS (
                              SELECT 1
                              FROM attendance previous_attendance
                              WHERE previous_attendance.program_id = previous_program.id
                                AND previous_attendance.employee_id = e.employee_number
                                AND UPPER(TRIM(previous_attendance.status)) = 'PRESENT'
                          )
                        ORDER BY COALESCE(previous_program.start_date, previous_nomination.nomination_date) DESC,
                                 previous_nomination.id DESC
                        LIMIT 1
                    ) AS previous_nominated_batch,

                    (
                        SELECT UPPER(TRIM(previous_nomination.status))
                        FROM nominations previous_nomination
                        JOIN programs previous_program
                            ON previous_program.id = previous_nomination.program_id
                        WHERE previous_nomination.employee_id = e.employee_number
                          AND previous_program.training_id = selected_program.training_id
                          AND previous_program.id <> selected_program.id
                          AND (
                              (selected_program.start_date IS NOT NULL
                               AND previous_program.start_date < selected_program.start_date)
                              OR
                              (selected_program.start_date IS NULL
                               AND previous_program.id < selected_program.id)
                          )
                          AND NOT EXISTS (
                              SELECT 1
                              FROM attendance previous_attendance
                              WHERE previous_attendance.program_id = previous_program.id
                                AND previous_attendance.employee_id = e.employee_number
                                AND UPPER(TRIM(previous_attendance.status)) = 'PRESENT'
                          )
                        ORDER BY COALESCE(previous_program.start_date, previous_nomination.nomination_date) DESC,
                                 previous_nomination.id DESC
                        LIMIT 1
                    ) AS previous_nomination_status,

                    CASE
                        WHEN EXISTS (
                            SELECT 1
                            FROM attendance a
                            JOIN programs previous_program
                                ON previous_program.id = a.program_id
                            WHERE a.employee_id = e.employee_number
                              AND previous_program.training_id = selected_program.training_id
                              AND previous_program.id <> selected_program.id
                              AND UPPER(TRIM(a.status)) = 'PRESENT'
                              AND (
                                  (selected_program.start_date IS NOT NULL
                                   AND previous_program.start_date < selected_program.start_date)
                                  OR
                                  (selected_program.start_date IS NULL
                                   AND previous_program.id < selected_program.id)
                              )
                        ) THEN 'NOT_ELIGIBLE'

                        WHEN EXISTS (
                            SELECT 1
                            FROM program_eligible_designations restriction
                            WHERE restriction.program_id = selected_program.id
                        )
                        AND NOT EXISTS (
                            SELECT 1
                            FROM program_eligible_designations restriction
                            WHERE restriction.program_id = selected_program.id
                              AND UPPER(TRIM(restriction.designation))
                                  = UPPER(TRIM(e.designation))
                        ) THEN 'NOT_ELIGIBLE'

                        WHEN EXISTS (
                            SELECT 1
                            FROM nominations existing
                            WHERE existing.program_id = selected_program.id
                              AND existing.employee_id = e.employee_number
                              AND UPPER(TRIM(existing.status)) <> 'CANCELLED'
                        ) THEN 'NOT_ELIGIBLE'

                        ELSE 'ELIGIBLE'
                    END AS eligibility_status

                FROM employees e
                JOIN sbu s ON s.id = e.sbu_id
                JOIN units u ON u.id = s.unit_id
                JOIN programs selected_program ON selected_program.id = ?

                ORDER BY e.employee_number
                """, (result, row) -> {

            String employeeId = result.getString("employee_number");
            String eligibilityStatus = result.getString("eligibility_status");
            String attendedYearValue = result.getString("attended_year");
            Integer attendedYear = attendedYearValue == null
                    ? null
                    : Integer.valueOf(attendedYearValue);
            String previousNominatedYearValue = result.getString("previous_nominated_year");
            Integer previousNominatedYear = previousNominatedYearValue == null
                    ? null
                    : Integer.valueOf(previousNominatedYearValue);
            String previousNominatedBatch = result.getString("previous_nominated_batch");
            String previousNominationStatus = result.getString("previous_nomination_status");

            boolean eligible = "ELIGIBLE".equals(eligibilityStatus);

            String reason = switch (eligibilityStatus) {
                case "NOT_ELIGIBLE" -> attendedYear != null
                        ? "Already attended this training in " + attendedYear
                        : "Does not meet the eligibility requirements";

                case "ELIGIBLE" -> previousNominationRemark(previousNominatedYear,
                        previousNominatedBatch, previousNominationStatus);

                default -> null;
            };

            return new NominationEmployeeEligibility(
                    employeeId,
                    result.getString("employee_name"),
                    result.getString("unit_name"),
                    result.getString("designation"),
                    eligible,
                    attendedYear,
                    reason,
                    eligibilityStatus);

        }, programId);

        List<String> eligibleEmployeeIds = employees.stream()
                .filter(NominationEmployeeEligibility::eligible)
                .map(NominationEmployeeEligibility::employeeId)
                .toList();

        return new EligibleNominationEmployeesResponse(
                eligibleEmployeeIds,
                eligibleEmployeeIds.size(),
                employees);
    }

    public NominationResponse create(NominationRequest request) {
        if (hasActiveNomination(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " already has an active nomination for this program");
        }
        if (hasPreviouslyAttended(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " has already attended this training in a previous batch.");
        }
        if (!hasEligibleDesignation(request.programId(), request.employeeId())) {
            throw new ConflictException("Employee " + request.employeeId()
                    + " does not have a designation eligible for this program");
        }
        String remarks = request.remarks();
        String previousNominationRemark = previousNominationRemark(request.programId(), request.employeeId());
        if (previousNominationRemark != null) {
            remarks = remarks == null || remarks.isBlank()
                    ? previousNominationRemark
                    : remarks.trim() + " | " + previousNominationRemark;
        }
        Long id = jdbc.insertAndReturnId(
                "INSERT INTO nominations (program_id, employee_id, nomination_date, status, remarks) VALUES (?, ?, ?, ?, ?)",
                request.programId(), request.employeeId(), LocalDate.now(), "PENDING", remarks);
        return get(id);
    }

    private String previousNominationRemark(Integer year, String batchNumber, String status) {
        if (year == null) {
            return null;
        }
        String batchText = batchNumber == null || batchNumber.isBlank()
                ? ""
                : " for batch " + batchNumber.trim();
        String history = "Previously nominated in " + year + batchText;
        if ("CANCELLED".equalsIgnoreCase(status)) {
            return history + "; previous nomination was cancelled/rejected. Eligible to nominate again.";
        }
        return history + "; attendance was not recorded. Eligible to nominate again.";
    }

    private String previousNominationRemark(Long programId, String employeeId) {
        List<String> remarks = jdbc.query("""
                SELECT YEAR(COALESCE(previous_program.start_date, previous_nomination.nomination_date)) AS previous_year,
                       previous_program.batch_number,
                       UPPER(TRIM(previous_nomination.status)) AS previous_status
                FROM nominations previous_nomination
                JOIN programs previous_program
                    ON previous_program.id = previous_nomination.program_id
                JOIN programs selected_program
                    ON selected_program.id = ?
                WHERE previous_nomination.employee_id = ?
                  AND previous_program.training_id = selected_program.training_id
                  AND previous_program.id <> selected_program.id
                  AND (
                      (selected_program.start_date IS NOT NULL
                       AND previous_program.start_date < selected_program.start_date)
                      OR
                      (selected_program.start_date IS NULL
                       AND previous_program.id < selected_program.id)
                  )
                  AND NOT EXISTS (
                      SELECT 1
                      FROM attendance previous_attendance
                      WHERE previous_attendance.program_id = previous_program.id
                        AND previous_attendance.employee_id = previous_nomination.employee_id
                        AND UPPER(TRIM(previous_attendance.status)) = 'PRESENT'
                  )
                ORDER BY COALESCE(previous_program.start_date, previous_nomination.nomination_date) DESC,
                         previous_nomination.id DESC
                LIMIT 1
                """, (result, row) -> previousNominationRemark(
                        result.getInt("previous_year"),
                        result.getString("batch_number"),
                        result.getString("previous_status")), programId, employeeId);
        return remarks.stream().findFirst().orElse(null);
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

        Boolean attended = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM attendance a
                    JOIN programs previous_program
                        ON previous_program.id = a.program_id
                    JOIN programs selected_program
                        ON selected_program.id = ?
                    WHERE a.employee_id = ?
                      AND previous_program.training_id = selected_program.training_id
                      AND previous_program.id <> selected_program.id
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                      AND (
                          (selected_program.start_date IS NOT NULL AND
                              (previous_program.start_date < selected_program.start_date
                               OR (previous_program.start_date IS NULL
                                   AND previous_program.id < selected_program.id)))
                          OR (selected_program.start_date IS NULL
                              AND previous_program.id < selected_program.id)
                      )
                )
                """, Boolean.class, programId, employeeId);

        return Boolean.TRUE.equals(attended);
    }

    private boolean hasConflictingAttendance(Long programId, String employeeId) {
        Boolean attendingAnotherProgram = jdbc.queryForObject(
                """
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
                        """,
                Boolean.class, programId, employeeId);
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
            return new NominationBulkResponse(0, 0, "No nominations supplied");
        }
        requests.forEach(this::create);
        return new NominationBulkResponse(requests.size(), 0, "Nominations created");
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

    @Transactional
    public NominationBulkResponse importFile(MultipartFile file, Long programId) {
        if (file == null || file.isEmpty())
            return new NominationBulkResponse(0, 0, "No nomination file was uploaded");
        if (programId == null)
            return new NominationBulkResponse(0, 0, "A program is required for the employee list");
        Integer programCount = jdbc.queryForObject("SELECT COUNT(*) FROM programs WHERE id = ?", Integer.class,
                programId);
        if (programCount == null || programCount == 0) {
            throw new ResourceNotFoundException("Program not found: " + programId);
        }

        List<List<String>> rows;
        try {
            rows = readImportRows(file);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Employee list could not be read: " + exception.getMessage(), exception);
        }
        if (rows.isEmpty())
            return new NominationBulkResponse(0, 0, "No nomination rows were found");

        Map<String, Integer> columns = importColumns(rows.get(0));
        Integer employeeColumn = columns.getOrDefault("employeeid", columns.get("employeenumber"));
        if (employeeColumn == null)
            employeeColumn = 0;
        Integer statusColumn = columns.getOrDefault("status", columns.get("nominationstatus"));
        Set<String> importedEmployeeIds = new HashSet<>();
        int created = 0;
        int updated = 0;
        Set<String> eligibleEmployeeIds = null;
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            String employeeNumber = valueAt(row, employeeColumn);
            if (employeeNumber.isBlank() || !importedEmployeeIds.add(employeeNumber))
                continue;

            String importedStatus = statusColumn == null ? "" : valueAt(row, statusColumn).trim();
            if (!importedStatus.isBlank()) {
                importedStatus = importedStatus.toUpperCase(Locale.ROOT);
                if (!Set.of("PENDING", "APPROVED", "CANCELLED").contains(importedStatus)) {
                    throw new IllegalArgumentException("Invalid nomination status on row " + (rowIndex + 1)
                            + ": " + importedStatus + ". Use PENDING, APPROVED, or CANCELLED.");
                }
            }

            List<Map.Entry<Long, String>> existing = jdbc.query(
                    "SELECT id, status FROM nominations WHERE program_id = ? AND employee_id = ? ORDER BY id DESC LIMIT 1",
                    (result, index) -> Map.entry(result.getLong("id"), result.getString("status")),
                    programId, employeeNumber);
            if (!existing.isEmpty()) {
                if (!importedStatus.isBlank() && !importedStatus.equalsIgnoreCase(existing.get(0).getValue())) {
                    updated += jdbc.update("UPDATE nominations SET status = ? WHERE id = ?",
                            importedStatus, existing.get(0).getKey());
                }
                continue;
            }

            if (eligibleEmployeeIds == null) {
                eligibleEmployeeIds = new HashSet<>(eligibleEmployees(programId).employeeIds());
            }
            if (!eligibleEmployeeIds.contains(employeeNumber))
                continue;

            String newStatus = importedStatus.isBlank() ? "PENDING" : importedStatus;
            created += jdbc.update(
                    "INSERT IGNORE INTO nominations (program_id, employee_id, nomination_date, status) VALUES (?, ?, CURRENT_DATE, ?)",
                    programId, employeeNumber, newStatus);
        }
        return new NominationBulkResponse(created, updated, "Employee nominations imported");
    }

    private List<List<String>> readImportRows(MultipartFile file) throws IOException {
        byte[] content = file.getBytes();
        if (!isExcelWorkbook(content)) {
            for (byte value : content) {
                if (value == 0) {
                    throw new IllegalArgumentException("The file is not a valid Excel workbook or CSV.");
                }
            }
            return parseCsv(new String(content, StandardCharsets.UTF_8));
        }

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            if (workbook.getNumberOfSheets() == 0)
                return List.of();
            var sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            List<List<String>> rows = new ArrayList<>();
            for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                var row = sheet.getRow(rowIndex);
                if (row == null) {
                    rows.add(List.of());
                    continue;
                }
                int columnCount = Math.max(0, row.getLastCellNum());
                List<String> values = new ArrayList<>(columnCount);
                for (int columnIndex = 0; columnIndex < columnCount; columnIndex++) {
                    values.add(formatter.formatCellValue(row.getCell(columnIndex)).trim());
                }
                rows.add(values);
            }
            return rows;
        }
    }

    private boolean isExcelWorkbook(byte[] content) {
        boolean ooxmlWorkbook = content.length >= 4
                && content[0] == 'P' && content[1] == 'K' && content[2] == 3 && content[3] == 4;
        boolean oleWorkbook = content.length >= 4
                && (content[0] & 0xFF) == 0xD0 && (content[1] & 0xFF) == 0xCF
                && (content[2] & 0xFF) == 0x11 && (content[3] & 0xFF) == 0xE0;
        return ooxmlWorkbook || oleWorkbook;
    }

    private Map<String, Integer> importColumns(List<String> header) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int index = 0; index < header.size(); index++) {
            String name = header.get(index).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            columns.put(name, index);
        }
        return columns;
    }

    private String valueAt(List<String> row, int column) {
        return column >= row.size() ? "" : row.get(column).trim();
    }

    private List<List<String>> parseCsv(String csv) {
        String content = csv.startsWith("\uFEFF") ? csv.substring(1) : csv;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < content.length(); index++) {
            char character = content.charAt(index);
            if (quoted) {
                if (character == '"' && index + 1 < content.length() && content.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else if (character == '"') {
                    quoted = false;
                } else {
                    field.append(character);
                }
            } else if (character == '"' && field.isEmpty()) {
                quoted = true;
            } else if (character == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (character == '\n' || character == '\r') {
                row.add(field.toString());
                field.setLength(0);
                if (!row.stream().allMatch(String::isBlank))
                    rows.add(row);
                row = new ArrayList<>();
                if (character == '\r' && index + 1 < content.length() && content.charAt(index + 1) == '\n')
                    index++;
            } else {
                field.append(character);
            }
        }
        if (quoted)
            throw new IllegalArgumentException("The CSV file contains an unterminated quoted field");
        if (!row.isEmpty() || !field.isEmpty()) {
            row.add(field.toString());
            if (!row.stream().allMatch(String::isBlank))
                rows.add(row);
        }
        return rows;
    }

    public byte[] export() {
        StringBuilder csv = new StringBuilder("id,programId,employeeId,status,remarks\n");
        list().items().forEach(
                nomination -> csv.append(nomination.id()).append(',').append(nomination.programId()).append(',')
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
        return new NominationResponse(id, request.programId(), request.employeeId(), request.status(),
                request.remarks(), null, null, null, null);
    }
}