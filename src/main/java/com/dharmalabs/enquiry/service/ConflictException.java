package com.dharmalabs.enquiry.service;

/** The request is valid, but not for the enquiry's current state. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
