package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Text is trimmed before validation, blank optional fields become null, and unstated choices become NOT_STATED. */
public record CreateEnquiryRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "\\+?[0-9 ()-]{7,24}", message = "must be a valid phone number") String phone,
        @Size(max = 120) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String businessName,
        @NotNull ServiceType serviceType,
        Budget budget,
        Timeline timeline,
        @NotBlank @Size(min = 20, max = 2000)
        @Pattern(regexp = "[^\\x00]*", message = "must not contain null characters") String message) {

    // PostgreSQL text cannot hold a null character, so it has to be refused here.
    private static final String ONE_LINE = "\\P{Cntrl}*";
    private static final String ONE_LINE_MESSAGE = "must be a single line of text";

    public CreateEnquiryRequest {
        name = trim(name);
        email = trim(email);
        phone = blankToNull(phone);
        businessName = blankToNull(businessName);
        budget = budget == null ? Budget.NOT_STATED : budget;
        timeline = timeline == null ? Timeline.NOT_STATED : timeline;
        message = trim(message);
    }

    private static String trim(String value) {
        return value == null ? null : value.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
