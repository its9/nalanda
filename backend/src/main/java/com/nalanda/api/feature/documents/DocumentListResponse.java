package com.nalanda.api.feature.documents;


/* Request, response, or domain data types used by the documents feature. */
import java.util.List;

public record DocumentListResponse(List<DocumentResponse> items, long total) {
}