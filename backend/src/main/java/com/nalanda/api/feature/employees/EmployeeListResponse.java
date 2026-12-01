package com.nalanda.api.feature.employees;


/* Request, response, or domain data types used by the employees feature. */
import java.util.List;

public record EmployeeListResponse(List<EmployeeResponse> items, long total) {
}