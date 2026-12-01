package com.nalanda.api.feature.feedback;


/* Request, response, or domain data types used by the feedback feature. */
public record FeedbackSummary(String programId, int responses, double contentRating,
                              double facultyRating, double facilityRating, double overallRating) {
}