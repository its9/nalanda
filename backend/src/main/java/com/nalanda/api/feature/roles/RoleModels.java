package com.nalanda.api.feature.roles;


/* Request, response, or domain data types used by the roles feature. */
import jakarta.validation.constraints.NotBlank;

import java.util.List;

record RoleRequest(@NotBlank String code, @NotBlank String name, String description) {
}

record RoleResponse(Long id, String code, String name, String description) {
}

record RoleListResponse(List<RoleResponse> items, long total) {
}