package com.nalanda.api.common;


/* Backend types for the api error feature. */
import java.time.Instant;
import java.util.Map;

public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fields) {
}