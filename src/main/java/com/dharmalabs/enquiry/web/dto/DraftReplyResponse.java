package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.DraftReply;
import com.dharmalabs.enquiry.domain.LeadBand;
import java.time.Instant;
import java.util.UUID;

public record DraftReplyResponse(UUID id, UUID enquiryId, LeadBand template, String body, Instant createdAt) {

    public static DraftReplyResponse from(DraftReply d) {
        return new DraftReplyResponse(d.getId(), d.getEnquiryId(), d.getTemplate(), d.getBody(), d.getCreatedAt());
    }
}
