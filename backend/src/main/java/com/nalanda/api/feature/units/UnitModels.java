package com.nalanda.api.feature.units;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record UnitRequest(
        @NotBlank @Size(max = 20, message = "Unit code cannot exceed 20 characters") String code,
        @NotBlank @Size(max = 100, message = "Unit name cannot exceed 100 characters") String name,
        String description) {
}

record UnitResponse(Long id, String code, String name, String description, String status) {
}

record UnitListResponse(List<UnitResponse> items, long total) {
}
