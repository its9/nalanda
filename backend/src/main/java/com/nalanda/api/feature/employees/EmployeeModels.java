package com.nalanda.api.feature.employees;


/* Request, response, or domain data types used by the employees feature. */
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonAlias;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.time.LocalDate;

record EmployeeRequest(
        @NotBlank @Pattern(regexp = "[0-9]+", message = "Employee ID must contain digits only")
        @Size(max = 20, message = "Employee ID cannot exceed 20 digits") String employeeId,
        @NotBlank String name,
        @NotBlank @Size(max = 20, message = "SBU code cannot exceed 20 characters") String sbuCode,
        @NotBlank String unit,
        @JsonAlias("email")
        @NotBlank @Email @Pattern(regexp = "(?i)^[^@\\s]+@bel\\.co\\.in$", message = "BEL email must end with @bel.co.in")
        @Size(max = 100) String belEmail,
        @Email @Size(max = 100) String personalEmail,
        @Pattern(regexp = "[0-9]*", message = "Phone must contain digits only") @Size(max = 20) String phone,
        @Pattern(regexp = "[0-9]*", message = "Internal phone number must contain digits only") @Size(max = 20) String internalPhone,
        String designation,
        LocalDate joiningDate,
        String status) {
    EmployeeRequest {
        sbuCode = sbuCode == null ? null : sbuCode.trim().toUpperCase(Locale.ROOT);
        designation = designation == null ? null : designation.trim().toUpperCase(Locale.ROOT);
    }
}

record EmployeeResponse(
        String employeeId,
        String name,
        String sbu,
        String sbuCode,
        String unit,
        String belEmail,
        String personalEmail,
        String phone,
        String internalPhone,
        String designation,
        LocalDate joiningDate,
        String status) {

    @JsonProperty("email")
    public String email() {
        return belEmail;
    }
}

record EmployeeImportResponse(int imported, String message) {
}

record EmployeeEmailOwner(String name, String employeeId) {
}

record EmployeeOption(String code, String name) {
}

record EmployeeOptionsResponse(List<EmployeeOption> units, Map<String, List<EmployeeOption>> sbus) {
}