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
                        LocalDateTime.of(2026, 12, 3, 10, 15), "true", "0" },
                new String[] { "employee_number", "status", "joining_date", "created_at",
                        "active_text", "inactive_numeric_text" });

        assertEquals(42L, row.getLong("EMPLOYEE_NUMBER"));
        assertEquals("ACTIVE", row.getString(2));
        assertEquals(LocalDate.of(2026, 12, 3), Objects.requireNonNull(row.getDate("joining_date")).toLocalDate());
        assertEquals(LocalDateTime.of(2026, 12, 3, 10, 15),
                Objects.requireNonNull(row.getTimestamp(4)).toLocalDateTime());
        assertEquals(true, row.getBoolean("active_text"));
        assertEquals(false, row.getBoolean("inactive_numeric_text"));
    }

    @Test
    void mapsBooleanAndNumericBooleanValues() {
        NativeRow row = new NativeRow(new Object[] { Boolean.TRUE, BigInteger.ZERO },
                new String[] { "active_boolean", "inactive_numeric" });

        assertEquals(true, row.getBoolean("active_boolean"));
        assertEquals(false, row.getBoolean("inactive_numeric"));
    }
}
