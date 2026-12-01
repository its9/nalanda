package com.nalanda.api.feature.nominations;


/* Focused tests for the nominations behavior and validation. */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class NominationsServiceTest {

    @Test
    void reportsAttendanceForSameProgramInPreviousCalendarYear() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Long programId = 12L;
        Long employeeId = 34L;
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
        Long employeeId = 34L;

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
}
