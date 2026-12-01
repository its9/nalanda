package com.nalanda.api.feature.reports;


/* Request, response, or domain data types used by the reports feature. */
import java.util.List;
import java.util.Map;

public record ReportResponse(String report, Map<String, Object> filters,
                             List<Map<String, Object>> rows, Map<String, Object> totals) {
}