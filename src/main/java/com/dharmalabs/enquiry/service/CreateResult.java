package com.dharmalabs.enquiry.service;

import com.dharmalabs.enquiry.web.dto.EnquiryResponse;

/** {@code created} is false when an Idempotency-Key replay returned the original enquiry. */
public record CreateResult(EnquiryResponse enquiry, boolean created) {
}
