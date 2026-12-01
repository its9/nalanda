package com.nalanda.api.feature.calendar;


/* Request, response, or domain data types used by the calendar feature. */
import java.util.List;
import java.util.Map;

public record CalendarResponse(Map<String, String> filters, List<CalendarEvent> events, long total) {
}