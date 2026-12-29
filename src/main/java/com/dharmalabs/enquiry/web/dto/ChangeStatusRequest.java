package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.EnquiryStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeStatusRequest(@NotNull EnquiryStatus status) {
}
