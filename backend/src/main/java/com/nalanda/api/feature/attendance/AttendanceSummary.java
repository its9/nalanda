package com.nalanda.api.feature.attendance;


/* Request, response, or domain data types used by the attendance feature. */
public record AttendanceSummary(int nominated, int present, int absent, double attendancePercentage) {
}