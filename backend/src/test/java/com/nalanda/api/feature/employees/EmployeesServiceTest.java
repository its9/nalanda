package com.nalanda.api.feature.employees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.feature.attendance.AttendanceService;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class EmployeesServiceTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void reportsDuplicateEmployeeIdWhenCreatingEmployee() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.existsByEmployeeId("12")).thenReturn(true);
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        EmployeeRequest request = new EmployeeRequest("12", "Existing Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        ConflictException exception = assertThrows(ConflictException.class, () -> service.create(request));

        assertEquals("Employee ID 12 already exists in the database", exception.getMessage());
        verify(repository, never()).create(request);
    }

    @Test
    void reportsDuplicateEmployeeIdWhenDatabaseRejectsInsert() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.existsByEmployeeId("12")).thenReturn(false, true);
        when(repository.create(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        EmployeeRequest request = new EmployeeRequest("12", "Existing Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        ConflictException exception = assertThrows(ConflictException.class, () -> service.create(request));

        assertEquals("Employee ID 12 already exists in the database", exception.getMessage());
    }

    @Test
    void reportsEmployeeWhoAlreadyUsesBelEmail() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.findBelEmailOwner("employee@bel.co.in", null))
                .thenReturn(java.util.Optional.of(new EmployeeEmailOwner("Existing Employee", "45")));
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        EmployeeRequest request = new EmployeeRequest("12", "New Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        ConflictException exception = assertThrows(ConflictException.class, () -> service.create(request));

        assertEquals("BEL email employee@bel.co.in is already used by Existing Employee (Employee ID 45)",
                exception.getMessage());
        verify(repository, never()).create(request);
    }

    @Test
    void reportsBelEmailOwnerWhenDatabaseRejectsDuplicateEmail() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.existsByEmployeeId("12")).thenReturn(false);
        when(repository.findBelEmailOwner("employee@bel.co.in", null))
                .thenReturn(java.util.Optional.empty(),
                        java.util.Optional.of(new EmployeeEmailOwner("Existing Employee", "45")));
        when(repository.create(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        EmployeeRequest request = new EmployeeRequest("12", "New Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        ConflictException exception = assertThrows(ConflictException.class, () -> service.create(request));

        assertEquals("BEL email employee@bel.co.in is already used by Existing Employee (Employee ID 45)",
                exception.getMessage());
    }

    @Test
    void updatesEmployeeByItsEmployeeNumberPrimaryKey() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        EmployeeResponse existing = new EmployeeResponse("123", "Employee", "Quality SBU",
                "QUALITY", "Quality Wing", "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");
        EmployeeResponse updated = new EmployeeResponse("124", "Employee", "Quality SBU",
                "QUALITY", "Quality Wing", "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");
        EmployeeRequest request = new EmployeeRequest("124", "Employee", "Quality SBU",
                "Quality Wing", "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");
        when(repository.findByEmployeeId("123")).thenReturn(java.util.Optional.of(existing));
        when(repository.existsByEmployeeIdAndEmployeeIdNot("124", "123")).thenReturn(false);
        when(repository.findBelEmailOwner("employee@bel.co.in", "123")).thenReturn(java.util.Optional.empty());
        when(repository.update("123", request)).thenReturn(updated);
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);

        assertEquals("124", service.update("123", request).employeeId());
        verify(repository).update("123", request);
    }

    @Test
    void loadsTrainingHistoryFromEmployeeAttendanceRecords() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        AttendanceService attendanceService = org.mockito.Mockito.mock(AttendanceService.class);
        EmployeeResponse employee = new EmployeeResponse("123", "Employee", "Quality SBU",
                "QUALITY", "Quality Wing", "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");
        when(repository.findByEmployeeId("123")).thenReturn(java.util.Optional.of(employee));
        EmployeesService service = new EmployeesService(repository, attendanceService, validator);

        service.trainingHistory("123");

        verify(attendanceService).byEmployee("123");
    }

    @Test
    void importsOnlyEmployeesWhoseIdsAreNotAlreadyInTheDatabase() throws Exception {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.existsByEmployeeId("100")).thenReturn(true);
        when(repository.existsByEmployeeId("200")).thenReturn(false);
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        byte[] content;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Employees");
            var header = sheet.createRow(0);
            String[] headers = {"employeeId", "name", "department", "unit", "email", "joiningDate"};
            for (int index = 0; index < headers.length; index++) {
                header.createCell(index).setCellValue(headers[index]);
            }
            String[][] employees = {
                {"100", "Existing Employee", "Quality", "Quality Wing", "existing@bel.co.in", "2026-11-15"},
                {"200", "New Employee", "Quality", "Quality Wing", "new@bel.co.in", "2026-12-01"}
            };
            for (int rowIndex = 0; rowIndex < employees.length; rowIndex++) {
                var row = sheet.createRow(rowIndex + 1);
                for (int columnIndex = 0; columnIndex < employees[rowIndex].length; columnIndex++) {
                    row.createCell(columnIndex).setCellValue(employees[rowIndex][columnIndex]);
                }
            }
            workbook.write(output);
            content = output.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "employees.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);

        EmployeeImportResponse response = service.importFile(file);

        assertEquals(1, response.imported());
        assertEquals("1 employees imported; skipped duplicate employee ID(s) already in the database: 100",
                response.message());
        verify(repository, never()).create(org.mockito.ArgumentMatchers.argThat(
                employee -> employee.employeeId().equals("100")));
        verify(repository).create(org.mockito.ArgumentMatchers.argThat(
                employee -> employee.employeeId().equals("200")
                        && employee.sbuCode().equals("QUALITY")
                        && LocalDate.of(2026, 12, 1).equals(employee.joiningDate())));
    }

    @Test
    void importsEmployeesFromCsvAndSkipsExistingIds() {
        EmployeesRepository repository = org.mockito.Mockito.mock(EmployeesRepository.class);
        when(repository.existsByEmployeeId("100")).thenReturn(true);
        when(repository.existsByEmployeeId("200")).thenReturn(false);
        EmployeesService service = new EmployeesService(repository,
                org.mockito.Mockito.mock(AttendanceService.class), validator);
        MockMultipartFile file = new MockMultipartFile("file", "employees.csv", "text/csv",
                ("employeeId,name,sbu,unit,email,phone,joiningDate\n"
                + "100,Existing Employee,Quality,Quality Wing,existing@bel.co.in,1234567890,2026-11-15\n"
                + "200,\"New, Employee\",Quality,Quality Wing,new@bel.co.in,0123456789,2026-12-01\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        EmployeeImportResponse response = service.importFile(file);

        assertEquals(1, response.imported());
        assertEquals("1 employees imported; skipped duplicate employee ID(s) already in the database: 100",
                response.message());
        verify(repository).create(org.mockito.ArgumentMatchers.argThat(
                employee -> employee.employeeId().equals("200")
                        && employee.name().equals("New, Employee")
                        && employee.sbuCode().equals("QUALITY")
                        && employee.phone().equals("0123456789")
                        && LocalDate.of(2026, 12, 1).equals(employee.joiningDate())));
    }
}
