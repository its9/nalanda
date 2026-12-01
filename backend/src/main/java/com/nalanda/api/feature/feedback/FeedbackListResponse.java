package com.nalanda.api.feature.feedback;


/* Request, response, or domain data types used by the feedback feature. */
import java.util.List;

public record FeedbackListResponse(List<FeedbackResponse> items, long total) {
}