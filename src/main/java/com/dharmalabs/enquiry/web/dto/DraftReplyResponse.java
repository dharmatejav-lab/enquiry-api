package com.dharmalabs.enquiry.web.dto;

import com.dharmalabs.enquiry.domain.DraftReply;
import com.dharmalabs.enquiry.domain.DraftStatus;
import com.dharmalabs.enquiry.domain.LeadBand;
import java.time.Instant;
import java.util.UUID;

public record DraftReplyResponse(UUID id, UUID enquiryId, LeadBand template, String body, DraftStatus status,
                                 int version, Instant createdAt, Instant updatedAt, Instant approvedAt) {

    public static DraftReplyResponse from(DraftReply d) {
        return new DraftReplyResponse(d.getId(), d.getEnquiryId(), d.getTemplate(), d.getBody(), d.getStatus(),
                d.getVersion(), d.getCreatedAt(), d.getUpdatedAt(), d.getApprovedAt());
    }
}
