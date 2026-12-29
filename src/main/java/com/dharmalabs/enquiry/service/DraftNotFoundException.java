package com.dharmalabs.enquiry.service;

import java.util.UUID;

public class DraftNotFoundException extends RuntimeException {

    public DraftNotFoundException(UUID draftId) {
        super("No draft with id " + draftId + " for this enquiry");
    }
}
