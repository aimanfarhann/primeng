package com.sakai.backend.notification;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A queued email. Written in the same transaction as the business event that
 * triggers it (so a dead email never rolls back an order), then drained by a
 * scheduled job with exponential backoff. See {@link OutboxDrainJob}.
 */
@Entity
@Table(name = "notification_outbox")
public class NotificationOutbox extends BaseEntity {

    @Column(nullable = false, length = 64)
    private String type;

    @Column(nullable = false, length = 320)
    private String recipient;

    @Column(nullable = false)
    private String subject;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> payload = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    protected NotificationOutbox() {
    }

    public NotificationOutbox(String type, String recipient, String subject,
                              Map<String, Object> payload, Instant nextAttemptAt) {
        this.type = type;
        this.recipient = recipient;
        this.subject = subject;
        this.payload = payload;
        this.status = NotificationStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = nextAttemptAt;
    }

    /** Claim for sending (PENDING → SENDING). The optimistic-lock version guards against a concurrent claim. */
    public void claim() {
        this.status = NotificationStatus.SENDING;
    }

    public void markSent() {
        this.status = NotificationStatus.SENT;
        this.lastError = null;
    }

    /** Failed but retryable: back to PENDING with an incremented attempt count and a later next-attempt time. */
    public void markRetry(String error, Instant nextAttemptAt) {
        this.attempts++;
        this.status = NotificationStatus.PENDING;
        this.lastError = error;
        this.nextAttemptAt = nextAttemptAt;
    }

    /** Failed terminally: no more attempts. */
    public void markFailed(String error) {
        this.attempts++;
        this.status = NotificationStatus.FAILED;
        this.lastError = error;
    }

    public String getType() {
        return type;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLastError() {
        return lastError;
    }
}
