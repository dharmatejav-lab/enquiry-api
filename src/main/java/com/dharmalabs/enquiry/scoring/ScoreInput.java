package com.dharmalabs.enquiry.scoring;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;

/** The only facts the scorer may use. */
public record ScoreInput(ServiceType serviceType, Budget budget, Timeline timeline,
                         boolean hasBusinessName, boolean hasPhone, String message) {
}
