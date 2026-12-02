package com.nalanda.api.feature.departments;


/* Request, response, or domain data types used by the departments feature. */
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

record DepartmentRequest(
        @Size(max = 20, message = "Department code cannot exceed 20 characters") String code,
        @NotBlank @Size(max = 100, message = "Department name cannot exceed 100 characters") String name,
        @NotBlank @Size(max = 20, message = "Unit code cannot exceed 20 characters") String unitCode,
        String description) {
}

record DepartmentResponse(
        Long id,
        String code,
        String name,
        String unitCode,
        String unitName,
        String description,
        String status) {
}

record DepartmentListResponse(List<DepartmentResponse> items, long total) {
}