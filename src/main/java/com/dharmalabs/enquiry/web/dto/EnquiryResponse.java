package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.EnquiryStatus;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ScoreItem;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EnquiryResponse(UUID id, String name, String email, String phone, String businessName,
                              ServiceType serviceType, Budget budget, Timeline timeline, String message,
                              int score, LeadBand band, List<ScoreItem> scoreBreakdown, List<String> flags,
                              EnquiryStatus status, Instant createdAt, Instant updatedAt) {

    public static EnquiryResponse from(Enquiry e) {
        return new EnquiryResponse(e.getId(), e.getName(), e.getEmail(), e.getPhone(), e.getBusinessName(),
                e.getServiceType(), e.getBudget(), e.getTimeline(), e.getMessage(), e.getScore(), e.getBand(),
                e.getScoreBreakdown(), e.getFlags(), e.getStatus(), e.getCreatedAt(), e.getUpdatedAt());
    }
}
