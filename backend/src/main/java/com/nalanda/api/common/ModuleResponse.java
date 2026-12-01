package com.nalanda.api.common;


/* Request, response, or domain data types used by the module response feature. */
import java.util.List;

public record ModuleResponse(String module, List<Object> items) {
}