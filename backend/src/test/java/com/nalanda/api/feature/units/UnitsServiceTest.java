package com.nalanda.api.feature.units;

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

class UnitsServiceTest {

    @Test
    void createsActiveUnitWithNormalizedCode() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("BLR"))).thenReturn(0);
        when(jdbc.insertAndReturnId(anyString(), eq("BLR"), eq("Bengaluru"), isNull())).thenReturn(7L);

        UnitResponse result = new UnitsService(jdbc)
                .create(new UnitRequest(" blr ", " Bengaluru ", " "));

        assertEquals(new UnitResponse(7L, "BLR", "Bengaluru", null, "ACTIVE"), result);
        verify(jdbc).insertAndReturnId(
                "INSERT INTO units (unit_code, unit_name, description, status) VALUES (?, ?, ?, 'ACTIVE')",
                "BLR", "Bengaluru", null);
    }

    @Test
    void rejectsDuplicateUnitCode() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("BLR"))).thenReturn(1);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> new UnitsService(jdbc).create(new UnitRequest("BLR", "Bengaluru", null)));

        assertEquals("Unit code BLR already exists", exception.getMessage());
        verify(jdbc, never()).insertAndReturnId(anyString(), eq("BLR"), eq("Bengaluru"), isNull());
    }

    @Test
    void updatesUnitDetailsAndKeepsItsStatus() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        UnitResponse current = new UnitResponse(7L, "BLR", "Bengaluru", null, "INACTIVE");
        when(jdbc.<UnitResponse>query(contains("WHERE id = ?"),
                ArgumentMatchers.<NativeRowMapper<UnitResponse>>any(), eq(7L)))
                .thenReturn(List.of(current));
        when(jdbc.queryForObject(contains("id <> ?"), eq(Integer.class), eq("BLR"), eq(7L)))
                .thenReturn(0);

        UnitResponse result = new UnitsService(jdbc)
                .update(7L, new UnitRequest("blr", "Bengaluru Unit", "Updated"));

        assertEquals(new UnitResponse(7L, "BLR", "Bengaluru Unit", "Updated", "INACTIVE"), result);
        verify(jdbc).update("UPDATE units SET unit_code = ?, unit_name = ?, description = ? WHERE id = ?",
                "BLR", "Bengaluru Unit", "Updated", 7L);
    }

    @Test
    void preventsDeletingUnitAssignedToSbus() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        UnitResponse unit = new UnitResponse(7L, "BLR", "Bengaluru", null, "ACTIVE");
        when(jdbc.<UnitResponse>query(contains("WHERE id = ?"),
                ArgumentMatchers.<NativeRowMapper<UnitResponse>>any(), eq(7L)))
                .thenReturn(List.of(unit));
        when(jdbc.queryForObject(contains("FROM sbu"), eq(Integer.class), eq(7L))).thenReturn(1);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> new UnitsService(jdbc).delete(7L));

        assertEquals("Cannot delete Unit Bengaluru because one or more SBUs are assigned to it",
                exception.getMessage());
        verify(jdbc, never()).update(anyString(), eq(7L));
    }
}
