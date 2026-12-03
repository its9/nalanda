package com.nalanda.api.feature.sbus;

/* Request, response, and list types for SBU management. */
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

record SbuRequest(
        @NotBlank @Size(max = 20, message = "SBU code cannot exceed 20 characters") String code,
        @NotBlank @Size(max = 100, message = "SBU name cannot exceed 100 characters") String name,
        @NotBlank @Size(max = 20, message = "Unit code cannot exceed 20 characters") String unitCode,
        String description,
        String status) {
}

record SbuResponse(
        Long id,
        String code,
        String name,
        String unitCode,
        String unitName,
        String description,
        String status) {
}

record SbuListResponse(List<SbuResponse> items, long total) {
}
