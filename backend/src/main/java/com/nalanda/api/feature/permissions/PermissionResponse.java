package com.nalanda.api.feature.permissions;


/* Request, response, or domain data types used by the permissions feature. */
import java.util.List;

public record PermissionResponse(Long roleId, String role, List<String> permissions) {
}