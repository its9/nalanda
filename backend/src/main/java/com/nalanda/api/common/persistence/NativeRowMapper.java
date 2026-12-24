package com.nalanda.api.common.persistence;

@FunctionalInterface
public interface NativeRowMapper<T> {
    T map(NativeRow row, int rowNumber);
}
