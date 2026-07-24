package com.sakai.backend.inventory;

import com.sakai.backend.common.BaseEntity;
import com.sakai.backend.common.exception.InsufficientStockException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Stock levels for a single variant. Available = on-hand − reserved. Guarded by
 * the inherited optimistic-lock {@code version} so concurrent reservations
 * cannot oversell.
 */
@Entity
@Table(name = "inventory_items")
public class InventoryItem extends BaseEntity {

    @Column(name = "variant_id", nullable = false, unique = true)
    private UUID variantId;

    @Column(name = "quantity_on_hand", nullable = false)
    private int quantityOnHand;

    @Column(name = "quantity_reserved", nullable = false)
    private int quantityReserved;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold = 5;

    protected InventoryItem() {
    }

    public InventoryItem(UUID variantId, int quantityOnHand) {
        this.variantId = variantId;
        this.quantityOnHand = quantityOnHand;
        this.quantityReserved = 0;
    }

    public int getAvailable() {
        return quantityOnHand - quantityReserved;
    }

    public int getLowStockThreshold() {
        return lowStockThreshold;
    }

    public void setLowStockThreshold(int lowStockThreshold) {
        this.lowStockThreshold = lowStockThreshold;
    }

    /** Reserves stock. Throws if not enough is available. */
    public void reserve(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Reservation quantity must be positive");
        }
        if (getAvailable() < quantity) {
            throw new InsufficientStockException(variantId, quantity, getAvailable());
        }
        quantityReserved += quantity;
    }

    /** Releases previously reserved stock back to available. */
    public void release(int quantity) {
        quantityReserved = Math.max(0, quantityReserved - quantity);
    }

    /** Confirms a sale: removes from both on-hand and reserved. */
    public void deduct(int quantity) {
        quantityOnHand = Math.max(0, quantityOnHand - quantity);
        quantityReserved = Math.max(0, quantityReserved - quantity);
    }

    /** Receives new stock. */
    public void receive(int quantity) {
        quantityOnHand += quantity;
    }

    /** Absolute adjustment (may be negative), never below zero. */
    public void adjust(int delta) {
        quantityOnHand = Math.max(0, quantityOnHand + delta);
    }

    public UUID getVariantId() {
        return variantId;
    }

    public int getQuantityOnHand() {
        return quantityOnHand;
    }

    public int getQuantityReserved() {
        return quantityReserved;
    }
}
