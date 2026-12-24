package com.nalanda.api.feature.nominations;

/* Request, response, or domain data types used by the nominations feature. */
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

record NominationRequest(
                @NotNull Long programId,
                @NotBlank @Pattern(regexp = "[0-9]+", message = "Employee ID must contain digits only") @Size(max = 20) String employeeId,
                @NotBlank String status,
                String remarks) {
}

record NominationResponse(
                Long id,
                Long programId,
                String employeeId,
                String status,
                String remarks,
                String employeeNumber,
                String employeeName,
                String programName,
                java.time.LocalDate nominationDate) {
}

record NominationListResponse(List<NominationResponse> items, long total) {
}

record EligibleNominationEmployeesResponse(
                List<String> employeeIds,
                long total,
                List<NominationEmployeeEligibility> employees) {
}

record NominationEmployeeEligibility(
                String employeeId,
                String employeeName,
                String unit,
                String designation,
                boolean eligible,
                Integer attendedYear,
                String eligibilityReason,
                String eligibilityStatus) {
}

record NominationBulkResponse(int created, int updated, String message) {
}

record PreviousAttendanceResponse(boolean alreadyAttendedPreviousYear, String message) {
}

record PreviousTrainingHistoryResponse(
                String employeeId,
                String employeeName,
                LocalDate attendanceDate,
                String attendanceStatus,
                String programName) {
}