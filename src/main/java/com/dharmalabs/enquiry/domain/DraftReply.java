package com.dharmalabs.enquiry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/** A reply for a human to review. Nothing in this application can send it. */
@Entity
@Table(name = "draft_replies")
public class DraftReply {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID enquiryId;

    /** The lead band whose template was used. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private LeadBand template;

    @Column(nullable = false)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DraftStatus status = DraftStatus.DRAFT;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant approvedAt;

    /** Makes the slower of two simultaneous changes fail instead of silently winning. */
    @Version
    private int version;

    protected DraftReply() {
        // for JPA
    }

    public DraftReply(UUID enquiryId, LeadBand template, String body) {
        this.enquiryId = enquiryId;
        this.template = template;
        this.body = body;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    /** New text has not been approved, so editing an approved draft takes the approval away. */
    public void edit(String newBody) {
        if (!body.equals(newBody)) {
            body = newBody;
            status = DraftStatus.DRAFT;
            approvedAt = null;
        }
    }

    /** Approving twice keeps the first approval time. */
    public void approve() {
        if (status != DraftStatus.APPROVED) {
            status = DraftStatus.APPROVED;
            approvedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getEnquiryId() {
        return enquiryId;
    }

    public LeadBand getTemplate() {
        return template;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public DraftStatus getStatus() {
        return status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public int getVersion() {
        return version;
    }
}
