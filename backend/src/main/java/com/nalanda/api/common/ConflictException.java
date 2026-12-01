package com.nalanda.api.common;


/* Domain exception used to report conflict exception failures to the API layer. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}