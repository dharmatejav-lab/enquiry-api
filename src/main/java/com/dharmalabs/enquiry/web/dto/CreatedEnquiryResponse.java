package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.EnquiryStatus;
import java.util.UUID;

/**
 * The receipt for the public create request. It carries no score, reasons or flags, and no later status:
 * anyone can call create, and those would tell a spammer how to get past the checks.
 */
public record CreatedEnquiryResponse(UUID id, EnquiryStatus status) {

    public static CreatedEnquiryResponse received(UUID id) {
        return new CreatedEnquiryResponse(id, EnquiryStatus.NEW);
    }
}
