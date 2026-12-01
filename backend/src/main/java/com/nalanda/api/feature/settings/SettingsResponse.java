package com.nalanda.api.feature.settings;


/* Request, response, or domain data types used by the settings feature. */
import java.util.Map;

public record SettingsResponse(String scope, Map<String, Object> values) {
}