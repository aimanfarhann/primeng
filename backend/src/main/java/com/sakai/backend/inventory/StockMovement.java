package com.sakai.backend.inventory;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Append-only audit record of a single stock change.
 */
@Entity
@Table(name = "stock_movements")
public class StockMovement extends BaseEntity {

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StockMovementType type;

    @Column(name = "quantity_delta", nullable = false)
    private int quantityDelta;

    @Column(name = "reference_type", length = 64)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(length = 512)
    private String note;

    @Column(name = "created_by")
    private String createdBy;

    protected StockMovement() {
    }

    public StockMovement(UUID variantId, StockMovementType type, int quantityDelta,
                         String referenceType, UUID referenceId, String note, String createdBy) {
        this.variantId = variantId;
        this.type = type;
        this.quantityDelta = quantityDelta;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.note = note;
        this.createdBy = createdBy;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public StockMovementType getType() {
        return type;
    }

    public int getQuantityDelta() {
        return quantityDelta;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public UUID getReferenceId() {
        return referenceId;
    }
}
