package com.dharmalabs.enquiry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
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

    @Column(nullable = false, updatable = false)
    private String body;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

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
}
