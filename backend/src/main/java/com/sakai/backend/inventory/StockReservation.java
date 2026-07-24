package com.sakai.backend.inventory;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A time-limited hold on stock for a variant, tied to a reference (e.g. a cart
 * or order). Expires after its {@code expiresAt}; the scheduled release job
 * frees ACTIVE reservations that have expired.
 */
@Entity
@Table(name = "stock_reservations")
public class StockReservation extends BaseEntity {

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReservationStatus status = ReservationStatus.ACTIVE;

    @Column(name = "reference_type", length = 64)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected StockReservation() {
    }

    public StockReservation(UUID variantId, int quantity, String referenceType, UUID referenceId, Instant expiresAt) {
        this.variantId = variantId;
        this.quantity = quantity;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.expiresAt = expiresAt;
        this.status = ReservationStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == ReservationStatus.ACTIVE;
    }

    public void markReleased() {
        this.status = ReservationStatus.RELEASED;
    }

    public void markDeducted() {
        this.status = ReservationStatus.DEDUCTED;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public int getQuantity() {
        return quantity;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
