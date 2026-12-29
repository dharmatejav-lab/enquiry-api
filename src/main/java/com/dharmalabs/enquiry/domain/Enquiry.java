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
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "enquiries")
public class Enquiry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    private String phone;

    private String businessName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ServiceType serviceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Budget budget;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Timeline timeline;

    @Column(nullable = false)
    private String message;

    @Column(nullable = false)
    private int score;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeadBand band;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<ScoreItem> scoreBreakdown = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<String> flags = List.of();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EnquiryStatus status = EnquiryStatus.NEW;

    @Column(updatable = false)
    private String idempotencyKey;

    @Column(nullable = false, updatable = false)
    private String requestHash;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** Makes the slower of two simultaneous updates fail instead of silently winning. */
    @Version
    private int version;

    protected Enquiry() {
        // for JPA
    }

    public Enquiry(String name, String email, String phone, String businessName, ServiceType serviceType,
                   Budget budget, Timeline timeline, String message, String idempotencyKey, String requestHash) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.businessName = businessName;
        this.serviceType = serviceType;
        this.budget = budget;
        this.timeline = timeline;
        this.message = message;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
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

    public void applyScore(int score, LeadBand band, List<ScoreItem> breakdown, List<String> flags) {
        this.score = score;
        this.band = band;
        this.scoreBreakdown = List.copyOf(breakdown);
        this.flags = List.copyOf(flags);
    }

    /** Callers check the move first; this guards against a missed check. */
    public void moveTo(EnquiryStatus target) {
        if (!status.canMoveTo(target)) {
            throw new IllegalStateException("Cannot move from " + status + " to " + target);
        }
        this.status = target;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getBusinessName() {
        return businessName;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public Budget getBudget() {
        return budget;
    }

    public Timeline getTimeline() {
        return timeline;
    }

    public String getMessage() {
        return message;
    }

    public int getScore() {
        return score;
    }

    public LeadBand getBand() {
        return band;
    }

    public List<ScoreItem> getScoreBreakdown() {
        return scoreBreakdown;
    }

    public List<String> getFlags() {
        return flags;
    }

    public EnquiryStatus getStatus() {
        return status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
