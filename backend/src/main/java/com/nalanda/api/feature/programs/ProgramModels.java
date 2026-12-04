package com.nalanda.api.feature.programs;


/* Request, response, or domain data types used by the programs feature. */
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

record ProgramRequest(
        @NotBlank String batchNumber,
        @NotBlank String code,
        @NotBlank String name,
        String coordinator,
        String unit,
        String hall,
        @NotBlank String type,
        @NotBlank String status,
        LocalDate startDate,
        LocalDate endDate,
        @Positive Integer programDays,
        @Positive Integer hoursPerDay,
        List<String> eligibleDesignations,
        @NotNull Long trainingId) {

    ProgramRequest(String batchNumber, String code, String name, String coordinator, String unit, String hall,
            String type, String status, LocalDate startDate, LocalDate endDate, Integer programDays,
            Integer hoursPerDay, List<String> eligibleDesignations) {
        this(batchNumber, code, name, coordinator, unit, hall, type, status, startDate, endDate, programDays,
                hoursPerDay, eligibleDesignations, null);
    }
}

record ProgramResponse(
        Long id,
        String batchNumber,
        String code,
        String name,
        String coordinator,
        String unit,
        String hall,
        String type,
        String status,
        Integer year,
        Integer month,
        Integer programDays,
        Integer hoursPerDay,
        LocalDate startDate,
        LocalDate endDate,
        List<String> eligibleDesignations,
        Long trainingId) {

    ProgramResponse(Long id, String batchNumber, String code, String name, String coordinator, String unit,
            String hall, String type, String status, Integer year, Integer month, Integer programDays,
            Integer hoursPerDay, LocalDate startDate, LocalDate endDate, List<String> eligibleDesignations) {
        this(id, batchNumber, code, name, coordinator, unit, hall, type, status, year, month, programDays,
                hoursPerDay, startDate, endDate, eligibleDesignations, null);
    }
}

record ProgramListResponse(List<ProgramResponse> items, long total) {
}

record ProgramRelatedResponse(List<Object> items, long total) {
}

record ProgramFolderResponse(Long programId, String path, List<String> folders, boolean created) {
}

record ProgramCalculationResponse(int programDays, int hoursPerDay, int nominated, int present,
                                  int absent, double attendancePercentage, int mandays, int trainingHours) {
}