package com.sakai.backend.promotion;

import com.sakai.backend.checkout.CheckoutCalculator;
import com.sakai.backend.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coupon validation, discount calculation, and atomic redemption (spec 5.7).
 */
@Service
public class CouponService {

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final CheckoutCalculator calculator;

    public CouponService(CouponRepository couponRepository, CouponRedemptionRepository redemptionRepository,
                         CheckoutCalculator calculator) {
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.calculator = calculator;
    }

    /** Validates a coupon for a subtotal/user, throwing 400 on any failed rule. */
    @Transactional(readOnly = true)
    public Coupon validate(String code, BigDecimal subtotal, UUID userId) {
        Coupon coupon = couponRepository.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> new BadRequestException("Invalid coupon code"));

        if (!coupon.isActive()) {
            throw new BadRequestException("This coupon is no longer active");
        }
        Instant now = Instant.now();
        if (coupon.getStartsAt() != null && now.isBefore(coupon.getStartsAt())) {
            throw new BadRequestException("This coupon is not yet valid");
        }
        if (coupon.getEndsAt() != null && now.isAfter(coupon.getEndsAt())) {
            throw new BadRequestException("This coupon has expired");
        }
        if (subtotal.compareTo(coupon.getMinSubtotal()) < 0) {
            throw new BadRequestException("A minimum spend of RM " + coupon.getMinSubtotal() + " is required");
        }
        if (coupon.getUsageLimit() != null && coupon.getUsageCount() >= coupon.getUsageLimit()) {
            throw new BadRequestException("This coupon has reached its usage limit");
        }
        if (coupon.getPerUserLimit() != null && userId != null
                && redemptionRepository.countByCouponIdAndUserId(coupon.getId(), userId) >= coupon.getPerUserLimit()) {
            throw new BadRequestException("You have already used this coupon the maximum number of times");
        }
        return coupon;
    }

    public BigDecimal computeDiscount(Coupon coupon, BigDecimal subtotal) {
        return calculator.computeDiscount(coupon.getType(), coupon.getValue(), coupon.getMaxDiscount(), subtotal);
    }

    /** Records a redemption and increments usage. Called once at order placement. */
    @Transactional
    public void redeem(Coupon coupon, UUID orderId, UUID userId, BigDecimal discount) {
        coupon.incrementUsage();
        couponRepository.save(coupon);
        redemptionRepository.save(new CouponRedemption(coupon.getId(), orderId, userId, discount));
    }
}
