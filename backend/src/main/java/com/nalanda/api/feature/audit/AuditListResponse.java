package com.nalanda.api.feature.audit;


/* Request, response, or domain data types used by the audit feature. */
import java.util.List;

public record AuditListResponse(List<AuditResponse> items, long total) {
}