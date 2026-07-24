package com.sakai.backend.promotion;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "coupon_redemptions")
public class CouponRedemption extends BaseEntity {

    @Column(name = "coupon_id", nullable = false)
    private UUID couponId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "discount_applied", nullable = false, precision = 19, scale = 2)
    private BigDecimal discountApplied;

    protected CouponRedemption() {
    }

    public CouponRedemption(UUID couponId, UUID orderId, UUID userId, BigDecimal discountApplied) {
        this.couponId = couponId;
        this.orderId = orderId;
        this.userId = userId;
        this.discountApplied = discountApplied;
    }

    public UUID getCouponId() {
        return couponId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getUserId() {
        return userId;
    }

    public BigDecimal getDiscountApplied() {
        return discountApplied;
    }
}
