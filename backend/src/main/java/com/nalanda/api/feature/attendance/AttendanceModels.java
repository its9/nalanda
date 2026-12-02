package com.nalanda.api.feature.attendance;


/* Request, response, or domain data types used by the attendance feature. */
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

record AttendanceRequest(
        @NotNull Long programId,
        @NotBlank @Pattern(regexp = "[0-9]+", message = "Employee ID must contain digits only")
        @Size(max = 20) String employeeId,
        @NotNull LocalDate date,
        @NotBlank String status,
        String remarks) {
}

record AttendanceResponse(Long id, Long programId, String employeeId, LocalDate date, String status,
                                 String programName, String employeeNumber, String employeeName,
                                 String wing, String hall, String gender, String remarks) {
}
