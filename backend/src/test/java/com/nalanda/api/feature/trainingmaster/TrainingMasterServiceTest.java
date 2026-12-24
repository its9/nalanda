package com.nalanda.api.feature.trainingmaster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRowMapper;

class TrainingMasterServiceTest {

    @Test
    void createsTrainingWithNormalizedCodeAndNullableFields() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        TrainingMasterResponse expected = new TrainingMasterResponse(17L, "SAFETY", "Safety Essentials",
                null, 2, true, "Workshop");
        when(jdbc.queryForObject(contains("training_master"), eq(Integer.class), eq("SAFETY"))).thenReturn(0);
        when(jdbc.insertAndReturnId(contains("INSERT INTO training_master"), eq("SAFETY"),
                eq("Safety Essentials"), isNull(), eq(2), eq(true), eq("Workshop"))).thenReturn(17L);
        when(jdbc.<TrainingMasterResponse>query(contains("WHERE training_id = ?"),
                ArgumentMatchers.<NativeRowMapper<TrainingMasterResponse>>any(), eq(17L)))
                .thenReturn(List.of(expected));

        TrainingMasterResponse result = new TrainingMasterService(jdbc).create(
                new TrainingMasterRequest(" safety ", " Safety Essentials ", " ", 2, true, "Workshop"));

        assertEquals(expected, result);
        verify(jdbc).insertAndReturnId(contains("INSERT INTO training_master"), eq("SAFETY"),
                eq("Safety Essentials"), isNull(), eq(2), eq(true), eq("Workshop"));
    }

    @Test
    void rejectsDuplicateTrainingCode() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(contains("training_master"), eq(Integer.class), eq("SAFETY"))).thenReturn(1);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> new TrainingMasterService(jdbc).create(
                        new TrainingMasterRequest("safety", "Safety Essentials", null, null, true, "Workshop")));

        assertEquals("Training code SAFETY already exists", exception.getMessage());
        verify(jdbc, never()).insertAndReturnId(anyString(), eq("SAFETY"), eq("Safety Essentials"),
                isNull(), isNull(), eq(true), eq("Workshop"));
    }

    @Test
    void updatesTrainingDetails() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        TrainingMasterResponse existing = new TrainingMasterResponse(17L, "SAFETY", "Safety Essentials",
                null, null, true, "Workshop");
        TrainingMasterResponse updated = new TrainingMasterResponse(17L, "SAFETY", "Safety Refresher",
                "Annual refresher", 1, false, "Workshop");
        when(jdbc.<TrainingMasterResponse>query(contains("WHERE training_id = ?"),
                ArgumentMatchers.<NativeRowMapper<TrainingMasterResponse>>any(), eq(17L)))
                .thenReturn(List.of(existing), List.of(updated));
        when(jdbc.queryForObject(contains("training_id <> ?"), eq(Integer.class), eq("SAFETY"), eq(17L)))
                .thenReturn(0);

        TrainingMasterResponse result = new TrainingMasterService(jdbc).update(17L,
                new TrainingMasterRequest("safety", "Safety Refresher", " Annual refresher ", 1, false, "Workshop"));

        assertEquals(updated, result);
        verify(jdbc).update(contains("UPDATE training_master"), eq("SAFETY"), eq("Safety Refresher"),
                eq("Annual refresher"), eq(1), eq(false), eq("Workshop"), eq(17L));
    }

    @Test
    void preventsDeletingTrainingUsedByAProgram() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        TrainingMasterResponse training = new TrainingMasterResponse(17L, "SAFETY", "Safety Essentials",
                null, null, true, "Workshop");
        when(jdbc.<TrainingMasterResponse>query(contains("WHERE training_id = ?"),
                ArgumentMatchers.<NativeRowMapper<TrainingMasterResponse>>any(), eq(17L)))
                .thenReturn(List.of(training));
        when(jdbc.queryForObject(contains("FROM programs"), eq(Integer.class), eq(17L))).thenReturn(1);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> new TrainingMasterService(jdbc).delete(17L));

        assertEquals("Cannot delete Safety Essentials because one or more programs use it",
                exception.getMessage());
        verify(jdbc, never()).update(anyString(), eq(17L));
    }
}
