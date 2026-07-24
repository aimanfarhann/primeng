package com.sakai.backend.order;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A line on an order. All product details are snapshotted at placement time
 * (spec 5.1) — totals are never recomputed from the live catalog.
 */
@Entity
@Table(name = "order_items")
public class OrderItem extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    @Column(name = "sku_snapshot", nullable = false)
    private String skuSnapshot;

    @Column(name = "product_name_snapshot", nullable = false)
    private String productNameSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "variant_attributes_snapshot", columnDefinition = "jsonb", nullable = false)
    private Map<String, String> variantAttributesSnapshot = new HashMap<>();

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 2)
    private BigDecimal lineTotal;

    protected OrderItem() {
    }

    public OrderItem(UUID orderId, UUID variantId, String skuSnapshot, String productNameSnapshot,
                     Map<String, String> attributes, BigDecimal unitPrice, int quantity) {
        this.orderId = orderId;
        this.variantId = variantId;
        this.skuSnapshot = skuSnapshot;
        this.productNameSnapshot = productNameSnapshot;
        this.variantAttributesSnapshot = attributes != null ? attributes : new HashMap<>();
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public String getSkuSnapshot() {
        return skuSnapshot;
    }

    public String getProductNameSnapshot() {
        return productNameSnapshot;
    }

    public Map<String, String> getVariantAttributesSnapshot() {
        return variantAttributesSnapshot;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
