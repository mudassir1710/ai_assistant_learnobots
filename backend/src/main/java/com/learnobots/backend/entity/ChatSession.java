package com.learnobots.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_session", indexes = @Index(name = "idx_chat_owner_expiry",
        columnList = "owner_token_hash, owner_expires_at"))
public class ChatSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Null identifies an anonymous session. Never attach a learner retroactively.
    private Long learnerId;

    @Column(nullable = false)
    private Long courseId;

    private LocalDateTime createdAt;

    // Nullable for legacy rows. Never backfill or transfer ownership on update.
    @JsonIgnore
    @Column(name = "owner_token_hash", length = 32, updatable = false)
    private byte[] ownerTokenHash;

    @JsonIgnore
    @Column(name = "owner_expires_at", updatable = false)
    private Instant ownerExpiresAt;

    @PrePersist
    void onCreate() { createdAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public Long getLearnerId() { return learnerId; }
    public void setLearnerId(Long learnerId) { this.learnerId = learnerId; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public byte[] getOwnerTokenHash() { return ownerTokenHash; }
    public Instant getOwnerExpiresAt() { return ownerExpiresAt; }
    public void setOwnership(byte[] tokenHash, Instant expiresAt) {
        ownerTokenHash = tokenHash;
        ownerExpiresAt = expiresAt;
    }
}
