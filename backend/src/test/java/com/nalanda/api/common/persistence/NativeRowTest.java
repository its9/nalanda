package com.nalanda.api.common.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import org.junit.jupiter.api.Test;

class NativeRowTest {

    @Test
    void mapsAliasesAndIndexedValuesToJavaTypes() {
        NativeRow row = new NativeRow(
                new Object[] { BigInteger.valueOf(42), "ACTIVE", LocalDate.of(2026, 12, 3),
                        LocalDateTime.of(2026, 12, 3, 10, 15) },
                new String[] { "employee_number", "status", "joining_date", "created_at" });

        assertEquals(42L, row.getLong("EMPLOYEE_NUMBER"));
        assertEquals("ACTIVE", row.getString(2));
        assertEquals(LocalDate.of(2026, 12, 3), Objects.requireNonNull(row.getDate("joining_date")).toLocalDate());
        assertEquals(LocalDateTime.of(2026, 12, 3, 10, 15),
                Objects.requireNonNull(row.getTimestamp(4)).toLocalDateTime());
    }
}
