package com.nalanda.api.feature.programs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;
import com.nalanda.api.common.persistence.NativeRowMapper;

class ProgramsRepositoryTest {

    @Test
    void loadsProgramTypesFromDatabase() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.<String>query(eq("SELECT type_name FROM program_types ORDER BY type_name"),
                ArgumentMatchers.<NativeRowMapper<String>>any()))
                .thenReturn(List.of("Certification"));

        assertEquals(List.of("Certification"), new ProgramsRepository(jdbc).types());
    }

    @Test
    void derivesProgramYearAndMonthFromMappedStartDate() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        NativeRow row = mock(NativeRow.class);
        LocalDate startDate = LocalDate.of(2026, 12, 1);
        when(row.getLong("id")).thenReturn(1L);
        when(row.getString("batch_number")).thenReturn("BATCH-1");
        when(row.getString("program_code")).thenReturn("PROGRAM-1");
        when(row.getString("program_name")).thenReturn("Training");
        when(row.getString("program_type")).thenReturn("Certification");
        when(row.getString("effective_status")).thenReturn("ONGOING");
        when(row.getString("eligible_designations")).thenReturn("");
        when(row.getString("training_id")).thenReturn("29");
        when(row.getInt("num_days")).thenReturn(5);
        when(row.getBigDecimal("total_hours")).thenReturn(new BigDecimal("30.00"));
        when(row.getDate("start_date")).thenReturn(Date.valueOf(startDate));
        when(row.getDate("end_date")).thenReturn(Date.valueOf(startDate.plusDays(4)));
        when(jdbc.<ProgramResponse>query(contains("WHERE p.id = ?"),
                ArgumentMatchers.<NativeRowMapper<ProgramResponse>>any(), eq(1L)))
                .thenAnswer(invocation -> {
                    NativeRowMapper<ProgramResponse> mapper = invocation.getArgument(1);
                    return List.of(mapper.map(row, 0));
                });

        ProgramResponse result = new ProgramsRepository(jdbc).findById(1L).orElseThrow();

        assertEquals(2026, result.year());
        assertEquals(12, result.month());
        assertEquals(29L, result.trainingId());
    }

    @Test
    void savesRequestedProgramDaysForPlannedPrograms() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        NativeRow row = mock(NativeRow.class);
        when(jdbc.<Long>query(eq("SELECT id FROM program_types WHERE LOWER(type_name) = LOWER(?) LIMIT 1"),
                ArgumentMatchers.<NativeRowMapper<Long>>any(), eq("Orientation")))
                .thenReturn(List.of(7L));
        when(jdbc.insertAndReturnId(contains("INSERT INTO programs"),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenReturn(1L);
        when(row.getLong("id")).thenReturn(1L);
        when(row.getString("batch_number")).thenReturn("BATCH-1");
        when(row.getString("program_code")).thenReturn("PROGRAM-1");
        when(row.getString("program_name")).thenReturn("Test program");
        when(row.getString("program_type")).thenReturn("Orientation");
        when(row.getString("effective_status")).thenReturn("PLANNED");
        when(row.getString("eligible_designations")).thenReturn("");
        when(row.getInt("num_days")).thenReturn(4);
        when(row.getBigDecimal("total_hours")).thenReturn(new BigDecimal("32.00"));
        when(jdbc.<ProgramResponse>query(contains("WHERE p.id = ?"),
                ArgumentMatchers.<NativeRowMapper<ProgramResponse>>any(), eq(1L)))
                .thenAnswer(invocation -> {
                    NativeRowMapper<ProgramResponse> mapper = invocation.getArgument(1);
                    return List.of(mapper.map(row, 0));
                });

        ProgramRequest request = new ProgramRequest("BATCH-1", "PROGRAM-1", "Test program", null, null, null,
                "Orientation", "PLANNED", null, null, 4, 8, null, 44L);
        new ProgramsRepository(jdbc).create(request);

        verify(jdbc).insertAndReturnId(contains("INSERT INTO programs"),
                eq("BATCH-1"), eq("PROGRAM-1"), eq("Test program"), isNull(), eq(7L),
                isNull(), isNull(), eq(4), eq(32), eq("PLANNED"), eq(44L));
    }

    @Test
    void updatesTheSelectedTrainingMasterId() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        ProgramResponse existing = new ProgramResponse(1L, "BATCH-1", "PROGRAM-1", "Test program", null, null,
                null, "Workshop", "PLANNED", null, null, 3, 8, null, null, List.of(), 11L);
        when(jdbc.<ProgramResponse>query(contains("WHERE p.id = ?"),
                ArgumentMatchers.<NativeRowMapper<ProgramResponse>>any(), eq(1L)))
                .thenReturn(List.of(existing), List.of(existing));
        when(jdbc.<Long>query(eq("SELECT id FROM program_types WHERE LOWER(type_name) = LOWER(?) LIMIT 1"),
                ArgumentMatchers.<NativeRowMapper<Long>>any(), eq("Workshop"))).thenReturn(List.of(7L));

        ProgramRequest request = new ProgramRequest("BATCH-1", "PROGRAM-1", "Test program", null, null, null,
                "Workshop", "PLANNED", null, null, 3, 8, null, 44L);
        new ProgramsRepository(jdbc).update(1L, request);

        verify(jdbc).update(contains("training_id = ? WHERE id = ?"),
                eq("BATCH-1"), eq("PROGRAM-1"), eq("Test program"), isNull(), eq(7L),
                isNull(), isNull(), eq(3), eq(24), eq("PLANNED"), eq(44L), eq(1L));
    }

    @Test
    void excludesSundaysWhenCalculatingScheduledProgramDays() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        LocalDate startDate = LocalDate.of(2026, 12, 6);
        LocalDate endDate = LocalDate.of(2026, 12, 12);
        ProgramResponse response = new ProgramResponse(1L, "BATCH-1", "PROGRAM-1", "Scheduled", null, null,
                null, "Workshop", "SCHEDULED", 2026, 12, 6, 8, startDate, endDate, List.of());
        stubProgramCreate(jdbc, response);

        ProgramRequest request = new ProgramRequest("BATCH-1", "PROGRAM-1", "Scheduled", null, null, null,
                "Workshop", "SCHEDULED", startDate, endDate, null, 8, null);
        new ProgramsRepository(jdbc).create(request);

        verify(jdbc).insertAndReturnId(contains("INSERT INTO programs"),
                eq("BATCH-1"), eq("PROGRAM-1"), eq("Scheduled"), isNull(), eq(7L),
                eq(startDate), eq(endDate), eq(6), eq(48), eq("SCHEDULED"), isNull());
    }

    @Test
    void honorsManuallyAdjustedProgramDaysForScheduledPrograms() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        LocalDate startDate = LocalDate.of(2026, 12, 6);
        LocalDate endDate = LocalDate.of(2026, 12, 12);
        ProgramResponse response = new ProgramResponse(1L, "BATCH-1", "PROGRAM-1", "Scheduled", null, null,
                null, "Workshop", "SCHEDULED", 2026, 12, 4, 8, startDate, endDate, List.of());
        stubProgramCreate(jdbc, response);

        ProgramRequest request = new ProgramRequest("BATCH-1", "PROGRAM-1", "Scheduled", null, null, null,
                "Workshop", "SCHEDULED", startDate, endDate, 4, 8, null);
        new ProgramsRepository(jdbc).create(request);

        verify(jdbc).insertAndReturnId(contains("INSERT INTO programs"),
                eq("BATCH-1"), eq("PROGRAM-1"), eq("Scheduled"), isNull(), eq(7L),
                eq(startDate), eq(endDate), eq(4), eq(32), eq("SCHEDULED"), isNull());
    }

    private void stubProgramCreate(JpaNativeQuery jdbc, ProgramResponse response) {
        when(jdbc.<Long>query(eq("SELECT id FROM program_types WHERE LOWER(type_name) = LOWER(?) LIMIT 1"),
                ArgumentMatchers.<NativeRowMapper<Long>>any(), eq("Workshop"))).thenReturn(List.of(7L));
        when(jdbc.insertAndReturnId(contains("INSERT INTO programs"),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any())).thenReturn(1L);
        when(jdbc.<ProgramResponse>query(contains("WHERE p.id = ?"),
                ArgumentMatchers.<NativeRowMapper<ProgramResponse>>any(), eq(1L))).thenReturn(List.of(response));
    }
}
