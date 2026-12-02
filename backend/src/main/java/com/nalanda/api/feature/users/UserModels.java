package com.nalanda.api.feature.users;


/* Request, response, or domain data types used by the users feature. */
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

record UserRequest(@NotBlank String username, @Email String email, @NotBlank String name, @NotBlank String role,
                   @Pattern(regexp = "[0-9]+", message = "Employee ID must contain digits only")
                   @Size(max = 20) String employeeId) {
}

record UserResponse(Long id, String username, String email, String name, String role, boolean active) {
}

record UserListResponse(List<UserResponse> items, long total) {
}

record UserActionResponse(Long id, String message, boolean active, String role) {
}