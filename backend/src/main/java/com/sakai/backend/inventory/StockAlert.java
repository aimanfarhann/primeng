package com.sakai.backend.inventory;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A back-in-stock subscription. Works for guests (email captured). Fires exactly
 * once: when the variant's available crosses 0 → &gt;0 the WAITING alert is
 * notified and marked SENT. Re-subscribing after that is a new alert.
 */
@Entity
@Table(name = "stock_alerts")
public class StockAlert extends BaseEntity {

    public enum Status {
        WAITING,
        SENT
    }

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.WAITING;

    protected StockAlert() {
    }

    public StockAlert(UUID variantId, String email) {
        this.variantId = variantId;
        this.email = email;
        this.status = Status.WAITING;
    }

    public void markSent() {
        this.status = Status.SENT;
    }

    /** Re-arm an existing (possibly already-fired) subscription. */
    public void resubscribe() {
        this.status = Status.WAITING;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public String getEmail() {
        return email;
    }

    public Status getStatus() {
        return status;
    }
}
