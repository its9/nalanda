package com.nalanda.api.common.persistence;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class NativeRow {

    private final Object[] values;
    private final Map<String, Object> valuesByAlias;

    NativeRow(Object[] values, String[] aliases) {
        this.values = values;
        this.valuesByAlias = new HashMap<>();
        for (int index = 0; index < aliases.length; index++) {
            if (aliases[index] != null) {
                valuesByAlias.put(aliases[index].toLowerCase(Locale.ROOT), values[index]);
            }
        }
    }

    public String getString(String column) {
        Object value = value(column);
        return value == null ? null : value.toString();
    }

    public String getString(int column) {
        Object value = value(column);
        return value == null ? null : value.toString();
    }

    public long getLong(String column) {
        return number(value(column)).longValue();
    }

    public long getLong(int column) {
        return number(value(column)).longValue();
    }

    public int getInt(String column) {
        return number(value(column)).intValue();
    }

    public int getInt(int column) {
        return number(value(column)).intValue();
    }

    public boolean getBoolean(String column) {
        Object value = value(column);
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean booleanValue) {
            return booleanValue;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof CharSequence text) {
            return switch (text.toString().trim().toLowerCase(Locale.ROOT)) {
                case "true", "1" -> true;
                case "false", "0" -> false;
                default -> throw new IllegalArgumentException(
                        "Unsupported boolean value for " + column + ": " + value);
            };
        }
        throw new IllegalArgumentException(
                "Unsupported boolean value for " + column + ": " + value.getClass().getName());
    }

    public double getDouble(String column) {
        return number(value(column)).doubleValue();
    }

    public BigDecimal getBigDecimal(String column) {
        Object value = value(column);
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    public BigDecimal getBigDecimal(int column) {
        Object value = value(column);
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    public byte[] getBytes(String column) {
        return (byte[]) value(column);
    }

    public java.sql.Date getDate(String column) {
        return date(value(column));
    }

    public java.sql.Date getDate(int column) {
        return date(value(column));
    }

    public Timestamp getTimestamp(String column) {
        return timestamp(value(column));
    }

    public Timestamp getTimestamp(int column) {
        return timestamp(value(column));
    }

    private Timestamp timestamp(Object value) {
        if (value == null || value instanceof Timestamp) {
            return (Timestamp) value;
        }
        if (value instanceof LocalDateTime dateTime) {
            return Timestamp.valueOf(dateTime);
        }
        if (value instanceof Instant instant) {
            return Timestamp.from(instant);
        }
        if (value instanceof java.util.Date date) {
            return new Timestamp(date.getTime());
        }
        throw new IllegalArgumentException("Unsupported timestamp value: " + value.getClass().getName());
    }

    private Object value(String column) {
        return valuesByAlias.get(column.toLowerCase(Locale.ROOT));
    }

    private Object value(int column) {
        return values[column - 1];
    }

    private Number number(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number number) {
            return number;
        }
        return new BigDecimal(value.toString());
    }

    private java.sql.Date date(Object value) {
        if (value == null || value instanceof java.sql.Date) {
            return (java.sql.Date) value;
        }
        if (value instanceof LocalDate localDate) {
            return java.sql.Date.valueOf(localDate);
        }
        if (value instanceof java.util.Date date) {
            return new java.sql.Date(date.getTime());
        }
        throw new IllegalArgumentException("Unsupported date value: " + value.getClass().getName());
    }
}
