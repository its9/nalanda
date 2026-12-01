package com.nalanda.api.feature.calendar;


/* Request, response, or domain data types used by the calendar feature. */
import java.util.List;
import java.util.Map;

record CalendarEntry(Long id, String type, String title, String date, String location) {
}