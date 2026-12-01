package com.nalanda.api.feature.permissions;


/* Request, response, or domain data types used by the permissions feature. */
import java.util.List;

record PermissionUpdateRequest(List<String> permissions) {
}

record PermissionListResponse(List<String> permissions, long total) {
}