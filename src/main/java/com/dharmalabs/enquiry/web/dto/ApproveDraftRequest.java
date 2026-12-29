package com.dharmalabs.enquiry.web.dto;

import jakarta.validation.constraints.NotNull;

/** The version is the one the approver read, so that only text they have seen gets approved. */
public record ApproveDraftRequest(@NotNull Integer version) {
}
