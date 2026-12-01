package com.nalanda.api.common;


/* Domain exception used to report resource not found exception failures to the API layer. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}