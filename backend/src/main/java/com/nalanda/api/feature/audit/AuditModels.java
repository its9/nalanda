package com.nalanda.api.feature.audit;


/* Request, response, or domain data types used by the audit feature. */
import java.time.Instant;

record AuditEntry(Long id, Long userId, String user, String action, String program,
                  Instant dateTime, String ipAddress) {
}