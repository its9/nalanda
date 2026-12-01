package com.nalanda.api.feature.calendar;


/* Request, response, or domain data types used by the calendar feature. */
public record CalendarEvent(Long id, String type, String title, String date, String location) {
}