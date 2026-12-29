package com.dharmalabs.enquiry.service;

import java.util.UUID;

public class EnquiryNotFoundException extends RuntimeException {

    public EnquiryNotFoundException(UUID id) {
        super("No enquiry with id " + id);
    }
}
