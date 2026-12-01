package com.nalanda.api.feature.programs;

import java.time.LocalDate;

public record ProgramImportRow(
        String batchNumber,
        String code,
        String name,
        String coordinator,
        String unit,
        String hall,
        String type,
        String status,
        LocalDate startDate,
        LocalDate endDate,
        Integer hoursPerDay) {
}
