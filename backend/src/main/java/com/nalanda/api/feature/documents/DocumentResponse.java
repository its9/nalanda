package com.nalanda.api.feature.documents;


/* Request, response, or domain data types used by the documents feature. */
import java.time.Instant;

public record DocumentResponse(Long id, Long programId, String filename, String contentType,
                               long size, Instant uploadedAt, String folder) {
}