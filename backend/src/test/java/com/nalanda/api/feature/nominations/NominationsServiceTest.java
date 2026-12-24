package com.nalanda.api.feature.nominations;


/* Focused tests for the nominations behavior and validation. */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRowMapper;
import com.nalanda.api.repository.NominationRepository;
import org.mockito.ArgumentMatchers;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;

class NominationsServiceTest {

    @Test
    void importUpdatesAnExistingNominationStatusFromCsv() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        when(jdbc.queryForObject(contains("FROM programs"), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.<Map.Entry<Long, String>>query(anyString(),
                ArgumentMatchers.<NativeRowMapper<Map.Entry<Long, String>>>any(), any(), any()))
                .thenReturn(List.of(Map.entry(75L, "PENDING")));
        when(jdbc.update("UPDATE nominations SET status = ? WHERE id = ?", "APPROVED", 75L)).thenReturn(1);

        MockMultipartFile file = new MockMultipartFile("file",
                ("Employee ID,Name,Program,Status\n" + employeeId + ",Employee,Program,APPROVED\n")
                        .getBytes(StandardCharsets.UTF_8));

        NominationBulkResponse result = new NominationsService(jdbc).importFile(file, programId);

        assertEquals(0, result.created());
        assertEquals(1, result.updated());
        verify(jdbc).update("UPDATE nominations SET status = ? WHERE id = ?", "APPROVED", 75L);
    }

    @Test
    void importUpdatesAnExistingNominationStatusFromExcel() throws Exception {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        when(jdbc.queryForObject(contains("FROM programs"), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.<Map.Entry<Long, String>>query(anyString(),
                ArgumentMatchers.<NativeRowMapper<Map.Entry<Long, String>>>any(), any(), any()))
                .thenReturn(List.of(Map.entry(75L, "PENDING")));
        when(jdbc.update("UPDATE nominations SET status = ? WHERE id = ?", "CANCELLED", 75L)).thenReturn(1);

        byte[] workbookBytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Nominations");
            sheet.createRow(0).createCell(0).setCellValue("Employee ID");
            sheet.getRow(0).createCell(1).setCellValue("Status");
            sheet.createRow(1).createCell(0).setCellValue(employeeId);
            sheet.getRow(1).createCell(1).setCellValue("CANCELLED");
            workbook.write(output);
            workbookBytes = output.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "nominations.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbookBytes);

        NominationBulkResponse result = new NominationsService(jdbc).importFile(file, programId);

        assertEquals(1, result.updated());
        verify(jdbc).update("UPDATE nominations SET status = ? WHERE id = ?", "CANCELLED", 75L);
    }

    @Test
    void eligibleEmployeesExcludePriorYearAttendanceAndOverlappingAttendance() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        int previousYear = LocalDate.now().getYear() - 1;
        java.sql.Date previousYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1));
        java.sql.Date currentYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.<String>query(contains("other_attendance.attendance_date BETWEEN selected_program.start_date"),
                ArgumentMatchers.<NativeRowMapper<String>>any(), eq(programId), eq(previousYearStart), eq(currentYearStart)))
                .thenReturn(List.of("34"));
        when(jdbc.<Map.Entry<String, Integer>>query(contains("MAX(YEAR(a.attendance_date))"),
                ArgumentMatchers.<NativeRowMapper<Map.Entry<String, Integer>>>any(), eq(programId),
                eq(previousYearStart), eq(currentYearStart)))
                .thenReturn(List.of(Map.entry("56", previousYear)));
        when(jdbc.<NominationEmployeeEligibility>query(
                contains("SELECT e.employee_number, e.employee_name, e.designation, u.unit_name"),
                ArgumentMatchers.<NativeRowMapper<NominationEmployeeEligibility>>any(), eq(programId)))
                .thenReturn(List.of(
                        new NominationEmployeeEligibility("34", "Employee 34", "Unit A", "DGM", true, null, null,
                                "ELIGIBLE"),
                        new NominationEmployeeEligibility("56", "Employee 56", "Unit B", "PE", false, previousYear,
                                "Attended this program in " + previousYear, "NOT_ELIGIBLE")));

        EligibleNominationEmployeesResponse result = new NominationsService(jdbc).eligibleEmployees(programId);

        assertEquals(List.of("34"), result.employeeIds());
        assertEquals(1, result.total());
        assertEquals("Unit A", result.employees().get(0).unit());
        assertEquals(previousYear, result.employees().get(1).attendedYear());
        assertFalse(result.employees().get(1).eligible());
        assertEquals("Attended this program in " + previousYear, result.employees().get(1).eligibilityReason());
        verify(jdbc).<String>query(ArgumentMatchers.<String>argThat(sql ->
                        sql.contains("attended_program.program_name")
                                && sql.contains("a.attendance_date >= ?")
                                && sql.contains("other_attendance.attendance_date BETWEEN selected_program.start_date AND selected_program.end_date")
                                && sql.contains("UPPER(TRIM(existing.status)) <> 'CANCELLED'")),
                ArgumentMatchers.<NativeRowMapper<String>>any(), eq(programId), eq(previousYearStart), eq(currentYearStart));
        verify(jdbc).<NominationEmployeeEligibility>query(
                ArgumentMatchers.<String>argThat(sql -> sql.contains("JOIN sbu s ON s.id = e.sbu_id")
                        && sql.contains("JOIN units u ON u.id = s.unit_id")
                        && sql.contains("AS eligibility_reason")),
                ArgumentMatchers.<NativeRowMapper<NominationEmployeeEligibility>>any(), eq(programId));
    }

    @Test
    void allowsRenominationAfterPreviousNominationWasCancelled() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        int previousYear = LocalDate.now().getYear() - 1;
        NominationResponse expected = new NominationResponse(123L, programId, employeeId, "PENDING", null,
                employeeId, "Employee 34", "Program 12", LocalDate.now());

        when(jdbc.queryForObject(contains("existing.status"), eq(Boolean.class), eq(programId), eq(employeeId)))
                .thenReturn(false);
        when(jdbc.queryForObject(contains("a.attendance_date >= ?"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1)))))
                .thenReturn(false);
        when(jdbc.queryForObject(contains("other_attendance.program_id <> selected_program.id"),
                eq(Boolean.class), eq(programId), eq(employeeId))).thenReturn(false);
        when(jdbc.queryForObject(contains("JOIN employees e"), eq(Boolean.class), eq(employeeId), eq(programId)))
                .thenReturn(true);
        when(jdbc.insertAndReturnId(contains("INSERT INTO nominations"), eq(programId), eq(employeeId),
                any(LocalDate.class), eq("PENDING"), isNull())).thenReturn(123L);
        when(jdbc.query(contains("WHERE n.id = ?"), ArgumentMatchers.<NativeRowMapper<NominationResponse>>any(), eq(123L)))
                .thenReturn(List.of(expected));

        NominationResponse result = new NominationsService(jdbc).create(
                new NominationRequest(programId, employeeId, "PENDING", null));

        assertEquals(expected, result);
    }

    @Test
    void preventsAnotherActiveNominationForTheSameEmployeeAndProgram() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        when(jdbc.queryForObject(contains("existing.status"), eq(Boolean.class), eq(programId), eq(employeeId)))
                .thenReturn(true);

        ConflictException exception = org.junit.jupiter.api.Assertions.assertThrows(ConflictException.class,
                () -> new NominationsService(jdbc).create(new NominationRequest(programId, employeeId, "PENDING", null)));

        assertEquals("Employee 34 already has an active nomination for this program", exception.getMessage());
    }

    @Test
    void reportsAttendanceForSameProgramInPreviousCalendarYear() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        int previousYear = LocalDate.now().getYear() - 1;

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(employeeId))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM attendance"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1)))))
                .thenReturn(true);

        PreviousAttendanceResponse result = new NominationsService(jdbc).previousAttendance(programId, employeeId);

        assertTrue(result.alreadyAttendedPreviousYear());
        assertEquals("This employee already attended this program in " + previousYear + ".", result.message());
    }

    @Test
    void doesNotReportPreviousAttendanceWhenNoPresentRecordExists() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(employeeId))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM attendance"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(LocalDate.now().getYear() - 1, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(LocalDate.now().getYear(), 1, 1)))))
                .thenReturn(false);

        PreviousAttendanceResponse result = new NominationsService(jdbc).previousAttendance(programId, employeeId);

        assertFalse(result.alreadyAttendedPreviousYear());
        assertEquals(null, result.message());
    }

    @Test
    void mapsPreviousTrainingHistoryFromTheNominationRepository() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        NominationRepository repository = mock(NominationRepository.class);
        Long trainingId = 44L;
        Long currentProgramId = 12L;
        LocalDate attendanceDate = LocalDate.of(2025, 6, 15);
        when(repository.findPreviousTrainingHistory(trainingId, currentProgramId))
                .thenReturn(List.<Object[]>of(
                        new Object[] {34L, "Employee 34", java.sql.Date.valueOf(attendanceDate),
                                "PRESENT", "Safety Essentials"},
                        new Object[] {56L, "Employee 56", null, null, "Safety Essentials"}));

        List<PreviousTrainingHistoryResponse> result = new NominationsService(jdbc, repository)
                .previousTrainingHistory(trainingId, currentProgramId);

        assertEquals(List.of(
                new PreviousTrainingHistoryResponse("34", "Employee 34", attendanceDate,
                        "PRESENT", "Safety Essentials"),
                new PreviousTrainingHistoryResponse("56", "Employee 56", null,
                        null, "Safety Essentials")), result);
        verify(repository).findPreviousTrainingHistory(trainingId, currentProgramId);
    }

    @Test
    void preventsNominationIfEmployeeAlreadyAttendedSameProgram() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        int previousYear = LocalDate.now().getYear() - 1;
        when(jdbc.queryForObject(contains("a.attendance_date >= ?"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1)))))
                .thenReturn(true);

        ConflictException exception = org.junit.jupiter.api.Assertions.assertThrows(ConflictException.class,
                () -> new NominationsService(jdbc).create(new NominationRequest(programId, employeeId, "PENDING", null)));

        assertEquals("Employee 34 attended this program in " + previousYear
                + " and is not eligible for nomination in " + LocalDate.now().getYear(), exception.getMessage());
    }

    @Test
    void preventsNominationWhenEmployeeHasAttendanceDuringProgramDates() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        int previousYear = LocalDate.now().getYear() - 1;
        when(jdbc.queryForObject(contains("a.attendance_date >= ?"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1)))))
                .thenReturn(false);
        when(jdbc.queryForObject(contains("other_attendance.program_id <> selected_program.id"),
                eq(Boolean.class), eq(programId), eq(employeeId))).thenReturn(true);

        ConflictException exception = org.junit.jupiter.api.Assertions.assertThrows(ConflictException.class,
                () -> new NominationsService(jdbc).create(new NominationRequest(programId, employeeId, "PENDING", null)));

        assertEquals("Employee 34 has attendance in another program during this program's dates",
                exception.getMessage());
    }

    @Test
    void preventsNominationWhenDesignationIsNotEligibleForProgram() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        Long programId = 12L;
        String employeeId = "34";
        int previousYear = LocalDate.now().getYear() - 1;
        when(jdbc.queryForObject(contains("a.attendance_date >= ?"), eq(Boolean.class), eq(programId), eq(employeeId),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1))),
                eq(java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1)))))
                .thenReturn(false);
        when(jdbc.queryForObject(contains("other_attendance.program_id <> selected_program.id"),
                eq(Boolean.class), eq(programId), eq(employeeId))).thenReturn(false);
        when(jdbc.queryForObject(contains("JOIN employees e"), eq(Boolean.class), eq(employeeId), eq(programId)))
                .thenReturn(false);

        ConflictException exception = org.junit.jupiter.api.Assertions.assertThrows(ConflictException.class,
                () -> new NominationsService(jdbc).create(new NominationRequest(programId, employeeId, "PENDING", null)));

        assertEquals("Employee 34 does not have a designation eligible for this program",
                exception.getMessage());
    }
}
