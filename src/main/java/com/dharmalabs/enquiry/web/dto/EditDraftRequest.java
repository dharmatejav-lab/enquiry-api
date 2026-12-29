package com.dharmalabs.enquiry.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The version is the one the editor read, so that nobody overwrites a change they have not seen. */
public record EditDraftRequest(
        @NotBlank @Size(max = 5000)
        @Pattern(regexp = "[^\\x00]*", message = "must not contain null characters") String body,
        @NotNull Integer version) {

    public EditDraftRequest {
        body = body == null ? null : body.strip();
    }
}
