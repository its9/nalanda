package com.nalanda.api.feature.trainingmaster;

import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record TrainingMasterRequest(
        @NotBlank @Size(max = 50, message = "Training code cannot exceed 50 characters") String code,
        @NotBlank @Size(max = 200, message = "Training name cannot exceed 200 characters") String name,
        String description,
        @Min(value = 0, message = "Repeat interval cannot be negative") Integer repeatAfterYears,
        @NotNull Boolean active,
        @NotBlank @Size(max = 50, message = "Program type cannot exceed 50 characters") String programType) {
}

record TrainingMasterResponse(
        Long id,
        String code,
        String name,
        String description,
        Integer repeatAfterYears,
        boolean active,
        String programType) {
}

record TrainingMasterListResponse(List<TrainingMasterResponse> items, long total) {
}
