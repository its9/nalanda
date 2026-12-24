package com.nalanda.api.dashboard;


/* Business workflows for the dashboard service feature; coordinates persistence and related services. */
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.csv.CsvParser;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;

@Service
public class DashboardService {

    private static final List<String> CERTIFICATION_FILE_HEADERS =
            List.of("programName", "employeeId");

    private final JpaNativeQuery jdbc;

    public DashboardService(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardController.DashboardSummary summary(Integer year, String wing) {
        String programFilter = year == null ? "" : " WHERE YEAR(start_date) = " + year;
        int programs = count("SELECT COUNT(*) FROM programs" + programFilter);
        int employees = count("SELECT COUNT(*) FROM employees");
        int nominations = count("SELECT COUNT(*) FROM nominations");
        double attendance = number("SELECT COALESCE(100.0 * SUM(CASE WHEN UPPER(status) = 'PRESENT' THEN 1 ELSE 0 END) / NULLIF(COUNT(*), 0), 0) FROM attendance").doubleValue();
        int trainingHours = number("SELECT COALESCE(SUM(total_hours), 0) FROM programs" + programFilter).intValue();
        int mandays = number("SELECT COALESCE(SUM(num_days), 0) FROM programs" + programFilter).intValue();
        return new DashboardController.DashboardSummary(programs, employees, nominations, attendance, mandays, trainingHours, year, wing);
    }

    public DashboardController.ChartData programs() {
        return groupedStatuses("SELECT status, COUNT(*) FROM programs GROUP BY status", List.of("COMPLETED", "ONGOING", "PLANNED", "CANCELLED"));
    }

    public long certifications() {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT certification_awards.employee_id)
                FROM (
                    SELECT CAST(a.employee_id AS CHAR) AS employee_id
                    FROM attendance a
                    JOIN programs p ON p.id = a.program_id
                    JOIN training_master tm ON tm.training_id = p.training_id
                    WHERE LOWER(TRIM(tm.program_type)) = 'certification'
                      AND UPPER(TRIM(p.status)) = 'COMPLETED'
                      AND UPPER(TRIM(a.status)) = 'PRESENT'
                    UNION ALL
                    SELECT pc.employee_id
                    FROM program_certifications pc
                    JOIN programs p ON p.id = pc.program_id
                    JOIN training_master tm ON tm.training_id = p.training_id
                    WHERE LOWER(TRIM(tm.program_type)) = 'certification'
                ) certification_awards
                """, Long.class);
    }

    @Transactional
    public void addCertifiedEmployee(Long programId, DashboardController.CertificationEmployeeRequest request) {
        requireCertificationProgram(programId);

        String employeeId = new BigInteger(request.employeeId().trim()).toString();
        boolean employeeExists = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM employees e
                    WHERE CAST(e.employee_number AS CHAR) = ?
                )
                """, Boolean.class, employeeId);
        String optionalName = employeeExists || request.employeeName() == null
                ? null : request.employeeName().trim();
        if (optionalName != null && optionalName.isEmpty()) {
            optionalName = null;
        }

        jdbc.update("""
                INSERT INTO program_certifications (program_id, employee_id, employee_name, certification_date)
                VALUES (?, ?, ?, CURRENT_DATE)
                ON DUPLICATE KEY UPDATE employee_name = COALESCE(VALUES(employee_name), employee_name)
                """, programId, employeeId, optionalName);
    }

    @Transactional
    public DashboardController.CertificationImportResponse importCertifiedEmployees(Long programId,
            MultipartFile file) {
        requireCertificationProgram(programId);
        return importCertificationFile(programId, file);
    }

    @Transactional
    public DashboardController.CertificationImportResponse importAllCertifiedEmployees(MultipartFile file) {
        return importCertificationFile(null, file);
    }

    private DashboardController.CertificationImportResponse importCertificationFile(Long selectedProgramId,
            MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Select a CSV or Excel certification file to import.");
        }

        String filename = file.getOriginalFilename();
        String normalizedFilename = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        try {
            List<List<String>> rows;
            if (normalizedFilename.endsWith(".csv")) {
                rows = CsvParser.parse(new String(file.getBytes(), StandardCharsets.UTF_8));
            } else if (normalizedFilename.endsWith(".xls") || normalizedFilename.endsWith(".xlsx")) {
                rows = readCertificationWorkbook(file);
            } else {
                throw new IllegalArgumentException("Certification files must be CSV, XLS, or XLSX.");
            }
            int imported = importCertificationRows(selectedProgramId, rows);
            return new DashboardController.CertificationImportResponse(imported,
                    imported + " certification record(s) imported or updated.");
        } catch (IOException exception) {
            throw new IllegalArgumentException("Certification import failed: " + exception.getMessage(), exception);
        }
    }

    public byte[] exportCertifiedEmployees(Long programId, String format) {
        String normalizedFormat = normalizeCertificationFormat(format);

        DashboardController.CertificationProgram program = certificationDetails().programs().stream()
                .filter(item -> item.programId().equals(programId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Certification program not found."));
        return exportCertificationRows(List.of(program), normalizedFormat);
    }

    public byte[] exportAllCertifiedEmployees(String format) {
        String normalizedFormat = normalizeCertificationFormat(format);
        return exportCertificationRows(certificationDetails().programs(), normalizedFormat);
    }

    private byte[] exportCertificationRows(List<DashboardController.CertificationProgram> programs,
            String format) {
        List<List<String>> rows = programs.stream()
                .flatMap(program -> program.employees().stream()
                        .map(employee -> List.of(
                                csvValue(program.certificationName()),
                                csvValue(employee.employeeId()))))
                .toList();
        if (format.equals("csv")) {
            return toCsv(CERTIFICATION_FILE_HEADERS, rows).getBytes(StandardCharsets.UTF_8);
        }
        return toWorkbook(CERTIFICATION_FILE_HEADERS, rows);
    }

    public byte[] exportCertificationTemplate(String format) {
        String normalizedFormat = normalizeCertificationFormat(format);
        if (normalizedFormat.equals("csv")) {
            return toCsv(CERTIFICATION_FILE_HEADERS, List.of()).getBytes(StandardCharsets.UTF_8);
        }
        return toWorkbook(CERTIFICATION_FILE_HEADERS, List.of());
    }

    public DashboardController.CertificationDetails certificationDetails() {
        LocalDate recentCutoff = LocalDate.now().minusDays(29);
        List<CertificationRecord> records = jdbc.query("""
                SELECT p.id AS program_id, p.program_name AS certification_name,
                       COALESCE(MAX(awards.certification_date), p.end_date, p.start_date) AS certification_date,
                       awards.employee_id, COALESCE(e.employee_name, pc.employee_name) AS employee_name,
                       e.designation, e.bel_email, e.phone,
                       e.joining_date, s.sbu_name, u.unit_name
                FROM programs p
                LEFT JOIN training_master tm ON tm.training_id = p.training_id
                LEFT JOIN (
                    SELECT a.program_id, CAST(a.employee_id AS CHAR) AS employee_id,
                           MAX(a.attendance_date) AS certification_date
                    FROM attendance a
                    JOIN programs completed_program ON completed_program.id = a.program_id
                    WHERE UPPER(TRIM(a.status)) = 'PRESENT'
                      AND UPPER(TRIM(completed_program.status)) = 'COMPLETED'
                    GROUP BY a.program_id, a.employee_id
                    UNION ALL
                    SELECT pc.program_id, pc.employee_id, pc.certification_date
                    FROM program_certifications pc
                ) awards ON awards.program_id = p.id
                LEFT JOIN employees e ON CAST(e.employee_number AS CHAR) = awards.employee_id
                LEFT JOIN program_certifications pc ON pc.program_id = awards.program_id
                    AND pc.employee_id = awards.employee_id
                LEFT JOIN sbu s ON s.id = e.sbu_id
                LEFT JOIN units u ON u.id = s.unit_id
                WHERE LOWER(TRIM(tm.program_type)) = 'certification'
                GROUP BY p.id, p.program_name, p.end_date, p.start_date, awards.employee_id,
                         e.employee_name, e.designation, e.bel_email, e.phone, e.joining_date,
                         pc.employee_name, s.sbu_name, u.unit_name
                ORDER BY certification_name, p.id, e.employee_name
                """, this::mapCertificationRecord);

        Map<Long, List<CertificationRecord>> recordsByProgram = new LinkedHashMap<>();
        Set<String> certifiedEmployees = new HashSet<>();
        Set<String> recentlyCertifiedEmployees = new HashSet<>();
        for (CertificationRecord record : records) {
            recordsByProgram.computeIfAbsent(record.programId(), ignored -> new ArrayList<>()).add(record);
            if (record.employeeId() != null) {
                certifiedEmployees.add(record.employeeId());
                if (isRecent(record.certificationDate(), recentCutoff)) {
                    recentlyCertifiedEmployees.add(record.employeeId());
                }
            }
        }

        List<DashboardController.CertificationProgram> programs = new ArrayList<>();
        recordsByProgram.forEach((programId, programRecords) -> {
            Map<String, CertificationRecord> employeesById = new LinkedHashMap<>();
            Map<String, Set<Integer>> yearsByEmployee = new LinkedHashMap<>();
            Map<String, LocalDate> latestDateByEmployee = new LinkedHashMap<>();
            Set<String> recentlyCertifiedInProgram = new HashSet<>();
            for (CertificationRecord record : programRecords) {
                if (record.employeeId() == null) {
                    continue;
                }
                employeesById.putIfAbsent(record.employeeId(), record);
                if (record.certificationYear() != null) {
                    yearsByEmployee.computeIfAbsent(record.employeeId(), ignored -> new LinkedHashSet<>())
                            .add(record.certificationYear());
                }
                if (record.certificationDate() != null) {
                    latestDateByEmployee.merge(record.employeeId(), record.certificationDate(),
                            (current, candidate) -> current.isAfter(candidate) ? current : candidate);
                    if (isRecent(record.certificationDate(), recentCutoff)) {
                        recentlyCertifiedInProgram.add(record.employeeId());
                    }
                }
            }
            List<DashboardController.CertifiedEmployee> employees = employeesById.values().stream()
                    .map(record -> new DashboardController.CertifiedEmployee(record.employeeId(),
                            record.employeeName(), record.designation(), record.belEmail(), record.phone(),
                            record.sbu(), record.unit(), record.joiningDate(),
                            latestDateByEmployee.get(record.employeeId()),
                            yearsByEmployee.getOrDefault(record.employeeId(), Set.of()).stream().sorted().toList()))
                    .toList();
            programs.add(new DashboardController.CertificationProgram(programId,
                    programRecords.get(0).certificationName(), employees.size(),
                    recentlyCertifiedInProgram.size(), employees));
        });
        return new DashboardController.CertificationDetails(certifiedEmployees.size(),
                recentlyCertifiedEmployees.size(), programs);
    }

    public DashboardController.ChartData attendance() {
        return groupedStatuses("SELECT UPPER(status), COUNT(*) FROM attendance GROUP BY UPPER(status)", List.of("PRESENT", "ABSENT"));
    }

    public DashboardController.ChartData nominations() {
        return groupedStatuses("SELECT UPPER(status), COUNT(*) FROM nominations GROUP BY UPPER(status)", List.of("APPROVED", "PENDING", "REJECTED"));
    }

    public DashboardController.ChartData employees() {
        List<UnitEmployeeCount> unitCounts = jdbc.query("""
                SELECT u.unit_name, COUNT(e.employee_number)
                FROM units u
                LEFT JOIN sbu s ON s.unit_id = u.id
                LEFT JOIN employees e ON e.sbu_id = s.id
                GROUP BY u.id, u.unit_name
                ORDER BY u.id
                """,
                (result, row) -> new UnitEmployeeCount(result.getString(1), result.getLong(2)));
        List<String> labels = unitCounts.stream().map(UnitEmployeeCount::unitName).toList();
        List<Number> values = unitCounts.stream().<Number>map(UnitEmployeeCount::employeeCount).toList();
        return chart(labels, values);
    }

    public DashboardController.ChartData faculty() {
        return groupedStatuses("SELECT UPPER(faculty_type), COUNT(*) FROM faculty GROUP BY UPPER(faculty_type)", List.of("INTERNAL", "EXTERNAL"));
    }

    public DashboardController.ChartData halls() {
        return groupedStatuses("SELECT UPPER(status), COUNT(*) FROM halls GROUP BY UPPER(status)", List.of("AVAILABLE", "BOOKED"));
    }

    public DashboardController.ChartData trainingHours() {
        return monthlySum("total_hours");
    }

    public DashboardController.ChartData mandays() {
        return monthlySum("num_days");
    }

    public DashboardController.ChartData monthly() {
        return monthlySum("program_count");
    }

    public DashboardController.ChartData yearly() {
        List<String> labels = jdbc.query("SELECT DISTINCT YEAR(start_date) FROM programs WHERE start_date IS NOT NULL ORDER BY 1", (result, row) -> String.valueOf(result.getInt(1)));
        List<Number> values = jdbc.query("SELECT YEAR(start_date), COUNT(*) FROM programs WHERE start_date IS NOT NULL GROUP BY YEAR(start_date) ORDER BY 1", (result, row) -> result.getInt(2));
        return chart(labels, values);
    }

    private DashboardController.ChartData monthlySum(String column) {
        if (column.equals("program_count")) {
            return chart(List.of(), List.<Number>of());
        }
        List<String> labels = jdbc.query("SELECT DATE_FORMAT(start_date, '%b') FROM programs WHERE start_date IS NOT NULL GROUP BY MONTH(start_date), DATE_FORMAT(start_date, '%b') ORDER BY MONTH(start_date)", (result, row) -> result.getString(1));
        List<Number> values = jdbc.query("SELECT DATE_FORMAT(start_date, '%b'), COALESCE(SUM(" + column + "), 0) FROM programs WHERE start_date IS NOT NULL GROUP BY MONTH(start_date), DATE_FORMAT(start_date, '%b') ORDER BY MONTH(start_date)", (result, row) -> result.getBigDecimal(2));
        return chart(labels, values);
    }

    private DashboardController.ChartData groupedStatuses(String sql, List<String> labels) {
        var counts = jdbc.query(sql, (result, row) -> new Object[] { result.getString(1), result.getLong(2) });
        List<Number> values = labels.stream().map(label -> counts.stream().filter(item -> label.equalsIgnoreCase(String.valueOf(item[0]))).map(item -> (Number) item[1]).findFirst().orElse(0L)).toList();
        return chart(labels, values);
    }

    private void requireCertificationProgram(Long programId) {
        long matchingPrograms = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM programs p
                JOIN training_master tm ON tm.training_id = p.training_id
                WHERE p.id = ? AND LOWER(TRIM(tm.program_type)) = 'certification'
                """, Long.class, programId);
        if (matchingPrograms == 0) {
            throw new ResourceNotFoundException("Certification program not found.");
        }
    }

    private String normalizeCertificationFormat(String format) {
        String normalizedFormat = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        if (!normalizedFormat.equals("csv") && !normalizedFormat.equals("xlsx")) {
            throw new IllegalArgumentException("Certification export format must be CSV or XLSX.");
        }
        return normalizedFormat;
    }

    private int importCertificationRows(Long selectedProgramId, List<List<String>> rows) {
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The certification file is empty.");
        }

        boolean programNameRequired = selectedProgramId == null;
        int headerRowIndex = findCertificationHeaderRow(rows, programNameRequired);
        Map<String, Integer> columns = certificationColumns(rows.get(headerRowIndex));
        int imported = 0;
        LocalDate defaultDate = LocalDate.now();
        for (int rowIndex = headerRowIndex + 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }

            Long programId = selectedProgramId;
            if (programNameRequired) {
                String programName = certificationValue(row, columns, "programname");
                if (programName == null || programName.isBlank()) {
                    throw new IllegalArgumentException("Missing programName on row " + (rowIndex + 1) + ".");
                }
                programId = certificationProgramId(programName, rowIndex + 1);
            }
            String rawEmployeeId = certificationValue(row, columns, "employeeid");
            if (rawEmployeeId == null || !rawEmployeeId.matches("[0-9]{1,20}")) {
                throw new IllegalArgumentException("Invalid employeeId on row " + (rowIndex + 1)
                        + ". Employee IDs must contain 1 to 20 digits.");
            }
            String employeeId = new BigInteger(rawEmployeeId).toString();
            String optionalName = null;
            jdbc.update("""
                    INSERT INTO program_certifications (program_id, employee_id, employee_name, certification_date)
                    VALUES (?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE
                        employee_name = COALESCE(VALUES(employee_name), employee_name),
                        certification_date = VALUES(certification_date)
                    """, programId, employeeId, optionalName, defaultDate);
            imported++;
        }
        return imported;
    }

    private Long certificationProgramId(String programName, int rowNumber) {
        List<Long> matches = jdbc.query("""
                SELECT p.id AS program_id
                FROM programs p
                JOIN training_master tm ON tm.training_id = p.training_id
                WHERE LOWER(TRIM(tm.program_type)) = 'certification'
                  AND LOWER(TRIM(p.program_name)) = LOWER(TRIM(?))
                ORDER BY p.id
                """, (row, index) -> row.getLong("program_id"), programName);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Unknown certification program on row " + rowNumber + ": "
                    + programName);
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException("Certification program name is ambiguous on row " + rowNumber + ": "
                    + programName);
        }
        return matches.get(0);
    }

    private List<List<String>> readCertificationWorkbook(MultipartFile file) throws IOException {
        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("The Excel file has no worksheets.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            List<List<String>> rows = new ArrayList<>();
            for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null) {
                    rows.add(List.of());
                    continue;
                }
                int cellCount = Math.max(0, row.getLastCellNum());
                List<String> values = new ArrayList<>(cellCount);
                for (int cellIndex = 0; cellIndex < cellCount; cellIndex++) {
                    Cell cell = row.getCell(cellIndex);
                    String value = "";
                    if (cell != null && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                            && DateUtil.isCellDateFormatted(cell)) {
                        value = DateUtil.getLocalDateTime(cell.getNumericCellValue()).toLocalDate().toString();
                    } else if (cell != null) {
                        value = formatter.formatCellValue(cell, evaluator).trim();
                    }
                    values.add(value);
                }
                rows.add(values);
            }
            return rows;
        }
    }

    private int findCertificationHeaderRow(List<List<String>> rows, boolean programNameRequired) {
        int lastCandidate = Math.min(rows.size() - 1, 10);
        for (int rowIndex = 0; rowIndex <= lastCandidate; rowIndex++) {
            Map<String, Integer> columns = certificationColumns(rows.get(rowIndex));
            if (columns.containsKey("employeeid")
                    && (!programNameRequired || columns.containsKey("programname"))) {
                return rowIndex;
            }
        }
        String requiredColumns = programNameRequired ? "programName and employeeId" : "employeeId";
        throw new IllegalArgumentException("Missing required certification column(s): " + requiredColumns + ".");
    }

    private Map<String, Integer> certificationColumns(List<String> headers) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int index = 0; index < headers.size(); index++) {
            String normalized = headers.get(index).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (normalized.equals("programname") || normalized.equals("certificationprogram")
                    || normalized.equals("program")) {
                columns.putIfAbsent("programname", index);
            } else if (normalized.equals("employeeid") || normalized.equals("employeenumber")
                    || normalized.equals("empid") || normalized.equals("id")) {
                columns.putIfAbsent("employeeid", index);
            }
        }
        return columns;
    }

    private String certificationValue(List<String> row, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        if (index == null || index >= row.size()) {
            return null;
        }
        return row.get(index).trim();
    }

    private String toCsv(List<String> headers, List<List<String>> rows) {
        List<String> allRows = new ArrayList<>();
        allRows.add(String.join(",", headers.stream().map(this::csvValue).toList()));
        for (List<String> row : rows) {
            allRows.add(String.join(",", row.stream().map(this::csvValue).toList()));
        }
        return String.join("\r\n", allRows) + "\r\n";
    }

    private String csvValue(Object value) {
        String text = value == null ? "" : value.toString();
        return text.matches(".*[\",\\r\\n].*") ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private byte[] toWorkbook(List<String> headers, List<List<String>> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Certifications");
            writeWorkbookRow(sheet.createRow(0), headers);
            for (int index = 0; index < rows.size(); index++) {
                writeWorkbookRow(sheet.createRow(index + 1), rows.get(index));
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create the certification Excel file.", exception);
        }
    }

    private void writeWorkbookRow(Row row, List<String> values) {
        for (int index = 0; index < values.size(); index++) {
            row.createCell(index).setCellValue(values.get(index));
        }
    }

    private int count(String sql) { return number(sql).intValue(); }
    private Number number(String sql) { return jdbc.queryForObject(sql, Number.class); }
    private DashboardController.ChartData chart(List<String> labels, List<Number> values) { return new DashboardController.ChartData(labels, values); }

    private CertificationRecord mapCertificationRecord(NativeRow row, int rowNumber) {
        java.sql.Date certificationSqlDate = row.getDate("certification_date");
        LocalDate certificationDate = certificationSqlDate == null ? null : certificationSqlDate.toLocalDate();
        java.sql.Date joiningSqlDate = row.getDate("joining_date");
        return new CertificationRecord(row.getLong("program_id"), row.getString("certification_name"),
                certificationDate == null ? null : certificationDate.getYear(), certificationDate,
                row.getString("employee_id"), row.getString("employee_name"), row.getString("designation"),
                row.getString("bel_email"), row.getString("phone"), row.getString("sbu_name"),
                row.getString("unit_name"), joiningSqlDate == null ? null : joiningSqlDate.toLocalDate());
    }

    private boolean isRecent(LocalDate date, LocalDate cutoff) {
        return date != null && !date.isBefore(cutoff) && !date.isAfter(LocalDate.now());
    }

    record CertificationRecord(Long programId, String certificationName, Integer certificationYear,
            LocalDate certificationDate, String employeeId, String employeeName, String designation,
            String belEmail, String phone, String sbu, String unit, LocalDate joiningDate) {
    }

    record UnitEmployeeCount(String unitName, long employeeCount) {}
}
