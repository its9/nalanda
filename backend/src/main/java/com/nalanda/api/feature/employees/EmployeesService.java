package com.nalanda.api.feature.employees;


/* Business workflows for the employees feature; coordinates persistence and related services. */
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Validator;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.csv.CsvParser;
import com.nalanda.api.feature.attendance.AttendanceListResponse;
import com.nalanda.api.feature.attendance.AttendanceService;

@Service
public class EmployeesService {

    private final EmployeesRepository repository;
    private final AttendanceService attendanceService;
    private final Validator validator;

    public EmployeesService(EmployeesRepository repository, AttendanceService attendanceService, Validator validator) {
        this.repository = repository;
        this.attendanceService = attendanceService;
        this.validator = validator;
    }

    public EmployeeListResponse list(String sbu, String unit) {
        List<EmployeeResponse> items = repository.list(sbu, unit);
        return new EmployeeListResponse(items, items.size());
    }

    public long reportCount() {
        return list(null, null).total();
    }

    public EmployeeResponse get(String employeeId) {
        return repository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        ensureEmployeeIdAvailable(request.employeeId());
        ensureBelEmailAvailable(request.belEmail(), null);
        try {
            return repository.create(request);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateKeyConflict(request, null, exception);
        }
    }

    @Transactional
    public EmployeeResponse update(String currentEmployeeId, EmployeeRequest request) {
        get(currentEmployeeId);
        if (repository.existsByEmployeeIdAndEmployeeIdNot(request.employeeId(), currentEmployeeId)) {
            throw duplicateEmployeeId(request.employeeId());
        }
        ensureBelEmailAvailable(request.belEmail(), currentEmployeeId);
        try {
            return repository.update(currentEmployeeId, request);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateKeyConflict(request, currentEmployeeId, exception);
        }
    }

    private void ensureEmployeeIdAvailable(String employeeId) {
        if (repository.existsByEmployeeId(employeeId)) {
            throw duplicateEmployeeId(employeeId);
        }
    }

    private ConflictException duplicateEmployeeId(String employeeId) {
        return new ConflictException("Employee ID " + employeeId + " already exists in the database");
    }

    private void ensureBelEmailAvailable(String belEmail, String excludedEmployeeId) {
        if (belEmail == null || belEmail.isBlank()) {
            return;
        }
        repository.findBelEmailOwner(belEmail, excludedEmployeeId)
                .ifPresent(owner -> {
                    throw duplicateBelEmail(belEmail, owner);
                });
    }

    private RuntimeException duplicateKeyConflict(EmployeeRequest request, String excludedEmployeeId,
            DataIntegrityViolationException exception) {
        var emailOwner = repository.findBelEmailOwner(request.belEmail(), excludedEmployeeId);
        if (emailOwner.isPresent()) {
            return duplicateBelEmail(request.belEmail(), emailOwner.get());
        }
        boolean employeeIdExists = excludedEmployeeId == null
                ? repository.existsByEmployeeId(request.employeeId())
                : repository.existsByEmployeeIdAndEmployeeIdNot(request.employeeId(), excludedEmployeeId);
        return employeeIdExists ? duplicateEmployeeId(request.employeeId()) : exception;
    }

    private ConflictException duplicateBelEmail(String belEmail, EmployeeEmailOwner owner) {
        return new ConflictException("BEL email " + belEmail + " is already used by " + owner.name()
                + " (Employee ID " + owner.employeeId() + ")");
    }

    @Transactional
    public void delete(String employeeId) {
        if (repository.delete(employeeId) == 0) {
            throw new ResourceNotFoundException("Employee not found: " + employeeId);
        }
    }

    public EmployeeListResponse search(String name, String employeeId) {
        List<EmployeeResponse> items = repository.search(name, employeeId);
        return new EmployeeListResponse(items, items.size());
    }

    public EmployeeOptionsResponse options() {
        return repository.options();
    }

    @Transactional
    public EmployeeImportResponse importFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return new EmployeeImportResponse(0, "No employee file was uploaded");
        }
        int imported = 0;
        List<String> duplicateEmployeeIds = new ArrayList<>();
        String filename = file.getOriginalFilename();
        String normalizedFilename = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        try {
            if (normalizedFilename.endsWith(".csv")) {
                imported = importCsv(CsvParser.parse(new String(file.getBytes(), StandardCharsets.UTF_8)),
                        duplicateEmployeeIds);
            } else if (normalizedFilename.endsWith(".xls") || normalizedFilename.endsWith(".xlsx")) {
                imported = importWorkbook(file.getInputStream(), duplicateEmployeeIds);
            } else {
                throw new IllegalArgumentException("Employee files must be CSV, XLS, or XLSX");
            }
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("Employee import failed: " + error.getMessage(), error);
        }
        String message = imported + " employees imported";
        if (!duplicateEmployeeIds.isEmpty()) {
            message += "; skipped duplicate employee ID(s) already in the database: "
                    + String.join(", ", duplicateEmployeeIds);
        }
        return new EmployeeImportResponse(imported, message);
    }

    private int importWorkbook(InputStream input, List<String> duplicateEmployeeIds) throws IOException {
        int imported = 0;
        DataFormatter formatter = new DataFormatter();
        try (InputStream source = input; Workbook workbook = WorkbookFactory.create(source)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("The Excel file has no worksheets");
            }
            Sheet sheet = workbook.getSheetAt(0);
            int headerRowIndex = findHeaderRow(sheet, formatter);
            Map<String, Integer> columns = columns(sheet.getRow(headerRowIndex), formatter);
            requireColumns(columns, "employeeid", "name", "sbu", "unit");
            for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || blank(row, formatter)) continue;
                ImportEmployeeRow employee = new ImportEmployeeRow(
                        value(row, columns, "employeeid", formatter),
                        value(row, columns, "name", formatter),
                        value(row, columns, "sbu", formatter),
                        value(row, columns, "unit", formatter),
                        value(row, columns, "email", formatter),
                        value(row, columns, "belemail", formatter),
                        value(row, columns, "personalemail", formatter),
                        value(row, columns, "phone", formatter),
                        value(row, columns, "internalphone", formatter),
                        value(row, columns, "designation", formatter),
                        joiningDate(row, columns, formatter),
                        value(row, columns, "status", formatter),
                        value(row, columns, "gender", formatter));
                if (importEmployee(employee, rowIndex + 1, duplicateEmployeeIds)) imported++;
            }
        }
        return imported;
    }

    private int importCsv(List<List<String>> rows, List<String> duplicateEmployeeIds) {
        if (rows.isEmpty()) throw new IllegalArgumentException("The employee CSV file is empty");
        int headerRowIndex = findHeaderRow(rows);
        Map<String, Integer> columns = columns(rows.get(headerRowIndex));
        requireColumns(columns, "employeeid", "name", "sbu", "unit");
        int imported = 0;
        for (int rowIndex = headerRowIndex + 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (blank(row)) continue;
            String joiningDateValue = value(row, columns, "joiningdate");
            LocalDate joiningDate = joiningDateValue == null || joiningDateValue.isBlank()
                    ? null : LocalDate.parse(joiningDateValue);
            ImportEmployeeRow employee = new ImportEmployeeRow(
                    value(row, columns, "employeeid"),
                    value(row, columns, "name"),
                    value(row, columns, "sbu"),
                    value(row, columns, "unit"),
                    value(row, columns, "email"),
                    value(row, columns, "belemail"),
                    value(row, columns, "personalemail"),
                    value(row, columns, "phone"),
                    value(row, columns, "internalphone"),
                    value(row, columns, "designation"),
                    joiningDate,
                    value(row, columns, "status"),
                    value(row, columns, "gender"));
            if (importEmployee(employee, rowIndex + 1, duplicateEmployeeIds)) imported++;
        }
        return imported;
    }

    private boolean importEmployee(ImportEmployeeRow row, int rowNumber, List<String> duplicateEmployeeIds) {
        if (repository.existsByEmployeeId(row.employeeId())) {
            duplicateEmployeeIds.add(row.employeeId());
            return false;
        }
        String belEmail = row.belEmail();
        String personalEmail = row.personalEmail();
        boolean legacyBelEmail = row.legacyEmail() != null
                && row.legacyEmail().toLowerCase(Locale.ROOT).endsWith("@bel.co.in");
        if ((belEmail == null || belEmail.isBlank()) && legacyBelEmail) {
            belEmail = row.legacyEmail();
        }
        if ((personalEmail == null || personalEmail.isBlank()) && row.legacyEmail() != null
                && !legacyBelEmail) {
            personalEmail = row.legacyEmail();
        }
        ensureBelEmailAvailable(belEmail, null);
        EmployeeRequest request = new EmployeeRequest(
                row.employeeId(),
                row.name(),
                row.sbu(),
                row.unit(),
                belEmail,
                personalEmail,
                row.phone(),
                row.internalPhone(),
                row.designation(),
                row.joiningDate(),
                defaultStatus(row.status()),
                row.gender());
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String errors = violations.stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .sorted()
                    .collect(java.util.stream.Collectors.joining(", "));
            throw new IllegalArgumentException("Invalid employee data on row " + rowNumber + ": " + errors);
        }
        repository.create(request);
        return true;
    }

    private int findHeaderRow(Sheet sheet, DataFormatter formatter) {
        int lastCandidate = Math.min(sheet.getLastRowNum(), 10);
        for (int rowIndex = 0; rowIndex <= lastCandidate; rowIndex++) {
            Map<String, Integer> candidate = columns(sheet.getRow(rowIndex), formatter);
            if (candidate.containsKey("employeeid") && candidate.containsKey("name")
                    && candidate.containsKey("sbu") && candidate.containsKey("unit")) {
                return rowIndex;
            }
        }
        return 0;
    }

    private int findHeaderRow(List<List<String>> rows) {
        int lastCandidate = Math.min(rows.size() - 1, 10);
        for (int rowIndex = 0; rowIndex <= lastCandidate; rowIndex++) {
            Map<String, Integer> candidate = columns(rows.get(rowIndex));
            if (candidate.containsKey("employeeid") && candidate.containsKey("name")
                    && candidate.containsKey("sbu") && candidate.containsKey("unit")) {
                return rowIndex;
            }
        }
        return 0;
    }

    private Map<String, Integer> columns(Row header, DataFormatter formatter) {
        if (header == null) {
            throw new IllegalArgumentException("The employee file has no header row");
        }
        List<String> headers = new ArrayList<>();
        for (int cellIndex = 0; cellIndex < header.getLastCellNum(); cellIndex++) {
            headers.add(formatter.formatCellValue(header.getCell(cellIndex)));
        }
        return columns(headers);
    }

    private Map<String, Integer> columns(List<String> headers) {
        Map<String, Integer> columns = new HashMap<>();
        for (int cellIndex = 0; cellIndex < headers.size(); cellIndex++) {
            String name = headers.get(cellIndex);
            if (!name.isBlank()) {
                addColumnAliases(columns, normalize(name), cellIndex);
            }
        }
        return columns;
    }

    private void addColumnAliases(Map<String, Integer> columns, String normalized, int cellIndex) {
        columns.put(normalized, cellIndex);
        if (normalized.equals("employeenumber")) columns.putIfAbsent("employeeid", cellIndex);
        if (normalized.equals("employeename")) columns.putIfAbsent("name", cellIndex);
        if (normalized.equals("dept") || normalized.equals("deptcode") || normalized.equals("deptname")
                || normalized.equals("departmentcode") || normalized.equals("departmentname")
                || normalized.equals("departmentcodeorname") || normalized.contains("department")) {
            columns.putIfAbsent("sbu", cellIndex);
        }
        if (normalized.equals("unitcode") || normalized.equals("unitname")
                || normalized.equals("unitcodeorname") || normalized.contains("unit")) {
            columns.putIfAbsent("unit", cellIndex);
        }
        if (normalized.equals("strategicbusinessunit")) {
            columns.putIfAbsent("sbu", cellIndex);
        }
        if (normalized.equals("internalphonenumber") || normalized.equals("internalphone")) {
            columns.putIfAbsent("internalphone", cellIndex);
        }
        if (normalized.equals("corporateemail") || normalized.equals("workemail")) {
            columns.putIfAbsent("belemail", cellIndex);
        }
    }

    private void requireColumns(Map<String, Integer> columns, String... required) {
        for (String column : required) {
            if (!columns.containsKey(column)) {
                throw new IllegalArgumentException("Missing required employee column: " + column);
            }
        }
    }

    private String value(List<String> row, Map<String, Integer> columns, String column) {
        Integer cellIndex = columns.get(column);
        return cellIndex == null || cellIndex >= row.size() ? null : row.get(cellIndex).trim();
    }

    private String value(Row row, Map<String, Integer> columns, String column, DataFormatter formatter) {
        Integer cellIndex = columns.get(column);
        return cellIndex == null ? null : formatter.formatCellValue(row.getCell(cellIndex)).trim();
    }

    private LocalDate joiningDate(Row row, Map<String, Integer> columns, DataFormatter formatter) {
        Integer cellIndex = columns.get("joiningdate");
        if (cellIndex == null) {
            return null;
        }
        Cell cell = row.getCell(cellIndex);
        if (cell == null || formatter.formatCellValue(cell).isBlank()) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return DateUtil.getLocalDateTime(cell.getNumericCellValue()).toLocalDate();
        }
        return LocalDate.parse(formatter.formatCellValue(cell).trim());
    }

    private boolean blank(Row row, DataFormatter formatter) {
        for (int cellIndex = row.getFirstCellNum(); cellIndex < row.getLastCellNum(); cellIndex++) {
            if (!formatter.formatCellValue(row.getCell(cellIndex)).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private boolean blank(List<String> row) {
        return row.stream().allMatch(String::isBlank);
    }

    private String defaultStatus(String status) {
        return status == null || status.isBlank() ? "ACTIVE" : status.toUpperCase(Locale.ROOT);
    }

    private String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private record ImportEmployeeRow(
            String employeeId,
            String name,
            String sbu,
            String unit,
            String legacyEmail,
            String belEmail,
            String personalEmail,
            String phone,
            String internalPhone,
            String designation,
            LocalDate joiningDate,
            String status,
            String gender) {
    }

    public byte[] export() {
        return repository.export();
    }

    public byte[] template() {
        return "employeeId,name,sbu,unit,belEmail,personalEmail,phone,internalPhone,designation,joiningDate,gender,status\n"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public EmployeeListResponse programs(String employeeId) {
        get(employeeId);
        return new EmployeeListResponse(List.of(), 0);
    }

    public EmployeeNominationHistoryResponse nominations(String employeeId) {
        get(employeeId);
        List<EmployeeNominationHistoryItem> items = repository.nominations(employeeId);
        return new EmployeeNominationHistoryResponse(items, items.size());
    }

    public EmployeeListResponse attendance(String employeeId) {
        get(employeeId);
        return new EmployeeListResponse(List.of(), 0);
    }

    public AttendanceListResponse attendanceRecords(String employeeId) {
        get(employeeId);
        return attendanceService.byEmployee(employeeId);
    }

    public EmployeeListResponse certificates(String employeeId) {
        get(employeeId);
        return new EmployeeListResponse(List.of(), 0);
    }

    public AttendanceListResponse trainingHistory(String employeeId) {
        get(employeeId);
        return attendanceService.byEmployee(employeeId);
    }

}