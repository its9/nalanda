package com.nalanda.api.feature.nominations;


/* Focused tests for the nominations behavior and validation. */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.nalanda.api.common.ConflictException;
import org.mockito.ArgumentMatchers;

class NominationsServiceTest {

    @Test
    void eligibleEmployeesExcludePriorYearAttendanceAndOverlappingAttendance() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Long programId = 12L;
        int previousYear = LocalDate.now().getYear() - 1;
        java.sql.Date previousYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear, 1, 1));
        java.sql.Date currentYearStart = java.sql.Date.valueOf(LocalDate.of(previousYear + 1, 1, 1));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(programId))).thenReturn(1);
        when(jdbc.<String>query(contains("other_attendance.attendance_date BETWEEN selected_program.start_date"),
                ArgumentMatchers.<RowMapper<String>>any(), eq(programId), eq(previousYearStart), eq(currentYearStart)))
                .thenReturn(List.of("34"));
        when(jdbc.<Map.Entry<String, Integer>>query(contains("MAX(YEAR(a.attendance_date))"),
                ArgumentMatchers.<RowMapper<Map.Entry<String, Integer>>>any(), eq(programId),
                eq(previousYearStart), eq(currentYearStart)))
                .thenReturn(List.of(Map.entry("56", previousYear)));
        when(jdbc.<NominationEmployeeEligibility>query(
                contains("SELECT e.employee_number, e.employee_name, e.designation, u.unit_name"),
                ArgumentMatchers.<RowMapper<NominationEmployeeEligibility>>any()))
                .thenReturn(List.of(
                        new NominationEmployeeEligibility("34", "Employee 34", "Unit A", "DGM", true, null),
                        new NominationEmployeeEligibility("56", "Employee 56", "Unit B", "PE", false, previousYear)));

        EligibleNominationEmployeesResponse result = new NominationsService(jdbc).eligibleEmployees(programId);

        assertEquals(List.of("34"), result.employeeIds());
        assertEquals(1, result.total());
        assertEquals("Unit A", result.employees().get(0).unit());
        assertEquals(previousYear, result.employees().get(1).attendedYear());
        assertFalse(result.employees().get(1).eligible());
        verify(jdbc).<String>query(ArgumentMatchers.<String>argThat(sql ->
                        sql.contains("attended_program.program_name")
                                && sql.contains("a.attendance_date >= ?")
                                && sql.contains("other_attendance.attendance_date BETWEEN selected_program.start_date AND selected_program.end_date")
                                && sql.contains("UPPER(TRIM(existing.status)) <> 'CANCELLED'")),
                ArgumentMatchers.<RowMapper<String>>any(), eq(programId), eq(previousYearStart), eq(currentYearStart));
    }

    @Test
    void allowsRenominationAfterPreviousNominationWasCancelled() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
        when(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class)).thenReturn(123L);
        when(jdbc.query(contains("WHERE n.id = ?"), ArgumentMatchers.<RowMapper<NominationResponse>>any(), eq(123L)))
                .thenReturn(List.of(expected));

        NominationResponse result = new NominationsService(jdbc).create(
                new NominationRequest(programId, employeeId, "PENDING", null));

        assertEquals(expected, result);
    }

    @Test
    void preventsAnotherActiveNominationForTheSameEmployeeAndProgram() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
    void preventsNominationIfEmployeeAlreadyAttendedSameProgram() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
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
