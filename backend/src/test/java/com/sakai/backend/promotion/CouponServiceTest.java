package com.sakai.backend.promotion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * §5.7 coupon rules: activation window, minimum spend, usage and per-user
 * limits, discount computation with a cap, and atomic redemption.
 */
class CouponServiceTest extends AbstractIntegrationTest {

    @Autowired
    private CouponService couponService;

    @Autowired
    private CouponRepository couponRepository;

    private Coupon save(CouponType type, BigDecimal value, BigDecimal minSubtotal, BigDecimal maxDiscount,
                        Integer usageLimit, Integer perUserLimit) {
        String code = "T" + UUID.randomUUID().toString().substring(0, 8);
        return couponRepository.save(new Coupon(code, type, value, minSubtotal, maxDiscount, usageLimit, perUserLimit));
    }

    @Test
    void validCouponReturnsAndDiscountIsCappedAtMaxDiscount() {
        Coupon coupon = save(CouponType.PERCENT, new BigDecimal("50"), new BigDecimal("50"),
                new BigDecimal("20"), null, null);

        Coupon validated = couponService.validate(coupon.getCode(), new BigDecimal("100.00"), null);
        assertThat(validated.getId()).isEqualTo(coupon.getId());

        // 50% of 100 = 50, capped at maxDiscount 20.
        BigDecimal discount = couponService.computeDiscount(validated, new BigDecimal("100.00"));
        assertThat(discount).isEqualByComparingTo("20.00");
    }

    @Test
    void belowMinimumSubtotalIsRejected() {
        Coupon coupon = save(CouponType.FIXED, new BigDecimal("10"), new BigDecimal("100"), null, null, null);

        assertThatThrownBy(() -> couponService.validate(coupon.getCode(), new BigDecimal("99.99"), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void inactiveCouponIsRejected() {
        Coupon coupon = save(CouponType.FIXED, new BigDecimal("10"), BigDecimal.ZERO, null, null, null);
        coupon.setActive(false);
        couponRepository.save(coupon);

        assertThatThrownBy(() -> couponService.validate(coupon.getCode(), new BigDecimal("100.00"), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void expiredCouponIsRejected() {
        Coupon coupon = save(CouponType.FIXED, new BigDecimal("10"), BigDecimal.ZERO, null, null, null);
        coupon.setEndsAt(Instant.now().minus(1, ChronoUnit.DAYS));
        couponRepository.save(coupon);

        assertThatThrownBy(() -> couponService.validate(coupon.getCode(), new BigDecimal("100.00"), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void usageLimitReachedIsRejected() {
        Coupon coupon = save(CouponType.FIXED, new BigDecimal("10"), BigDecimal.ZERO, null, 1, null);

        couponService.redeem(coupon, UUID.randomUUID(), null, new BigDecimal("10.00"));

        assertThat(couponRepository.findByCode(coupon.getCode()).orElseThrow().getUsageCount()).isEqualTo(1);
        assertThatThrownBy(() -> couponService.validate(coupon.getCode(), new BigDecimal("100.00"), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void perUserLimitIsEnforced() {
        Coupon coupon = save(CouponType.FIXED, new BigDecimal("10"), BigDecimal.ZERO, null, null, 1);
        UUID userId = UUID.randomUUID();

        couponService.redeem(coupon, UUID.randomUUID(), userId, new BigDecimal("10.00"));

        assertThatThrownBy(() -> couponService.validate(coupon.getCode(), new BigDecimal("100.00"), userId))
                .isInstanceOf(BadRequestException.class);
        // A different user is still allowed.
        assertThat(couponService.validate(coupon.getCode(), new BigDecimal("100.00"), UUID.randomUUID())).isNotNull();
    }
}
