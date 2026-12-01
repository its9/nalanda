package com.nalanda.api.feature.attendance;


/* Request, response, or domain data types used by the attendance feature. */
import java.util.List;

public record AttendanceListResponse(List<AttendanceResponse> items, long total) {
}