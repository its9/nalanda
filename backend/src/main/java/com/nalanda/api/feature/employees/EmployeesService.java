package com.nalanda.api.feature.employees;


/* Business workflows for the employees feature; coordinates persistence and related services. */
import java.io.IOException;
import java.io.InputStream;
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
        DataFormatter formatter = new DataFormatter();
        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            int headerRowIndex = findHeaderRow(sheet, formatter);
            Map<String, Integer> columns = columns(sheet.getRow(headerRowIndex), formatter);
            requireColumns(columns, "employeeid", "name", "sbu", "unit");
            for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || blank(row, formatter)) {
                    continue;
                }
                String legacyEmail = value(row, columns, "email", formatter);
                String belEmail = value(row, columns, "belemail", formatter);
                String personalEmail = value(row, columns, "personalemail", formatter);
                String employeeId = value(row, columns, "employeeid", formatter);
                if (repository.existsByEmployeeId(employeeId)) {
                    duplicateEmployeeIds.add(employeeId);
                    continue;
                }
                LocalDate joiningDate = joiningDate(row, columns, formatter);
                boolean legacyBelEmail = legacyEmail != null
                        && legacyEmail.toLowerCase(Locale.ROOT).endsWith("@bel.co.in");
                if ((belEmail == null || belEmail.isBlank()) && legacyBelEmail) {
                    belEmail = legacyEmail;
                }
                if ((personalEmail == null || personalEmail.isBlank()) && legacyEmail != null
                        && !legacyBelEmail) {
                    personalEmail = legacyEmail;
                }
                ensureBelEmailAvailable(belEmail, null);
                EmployeeRequest request = new EmployeeRequest(
                        employeeId,
                        value(row, columns, "name", formatter),
                        value(row, columns, "sbu", formatter),
                        value(row, columns, "unit", formatter),
                        belEmail,
                        personalEmail,
                        value(row, columns, "phone", formatter),
                        value(row, columns, "internalphone", formatter),
                        value(row, columns, "designation", formatter),
                        joiningDate,
                        defaultStatus(value(row, columns, "status", formatter)));
                var violations = validator.validate(request);
                if (!violations.isEmpty()) {
                    String errors = violations.stream()
                            .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                            .sorted()
                            .collect(java.util.stream.Collectors.joining(", "));
                    throw new IllegalArgumentException("Invalid employee data on row " + (rowIndex + 1) + ": " + errors);
                }
                repository.create(request);
                imported++;
            }
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("Employee Excel import failed: " + error.getMessage(), error);
        }
        String message = imported + " employees imported";
        if (!duplicateEmployeeIds.isEmpty()) {
            message += "; skipped duplicate employee ID(s) already in the database: "
                    + String.join(", ", duplicateEmployeeIds);
        }
        return new EmployeeImportResponse(imported, message);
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

    private Map<String, Integer> columns(Row header, DataFormatter formatter) {
        if (header == null) {
            throw new IllegalArgumentException("The Excel file has no header row");
        }
        Map<String, Integer> columns = new HashMap<>();
        for (int cellIndex = 0; cellIndex < header.getLastCellNum(); cellIndex++) {
            String name = formatter.formatCellValue(header.getCell(cellIndex));
            if (!name.isBlank()) {
                String normalized = normalize(name);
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
        }
        return columns;
    }

    private void requireColumns(Map<String, Integer> columns, String... required) {
        for (String column : required) {
            if (!columns.containsKey(column)) {
                throw new IllegalArgumentException("Missing required Excel column: " + column);
            }
        }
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

    private String defaultStatus(String status) {
        return status == null || status.isBlank() ? "ACTIVE" : status.toUpperCase(Locale.ROOT);
    }

    private String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public byte[] export() {
        return repository.export();
    }

    public byte[] template() {
        return "employeeId,name,sbu,unit,belEmail,personalEmail,phone,internalPhone,designation,joiningDate,status\n"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public EmployeeListResponse programs(String employeeId) {
        get(employeeId);
        return new EmployeeListResponse(List.of(), 0);
    }

    public EmployeeListResponse nominations(String employeeId) {
        get(employeeId);
        return new EmployeeListResponse(List.of(), 0);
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