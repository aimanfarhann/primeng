package com.sakai.backend.returns;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Phase 14: proportional refund to the sen. Rule: refund = returnedGoods / subtotal
 * × (subtotal − discount + tax); shipping never refunded.
 */
class ReturnRefundCalculatorTest {

    @Test
    void couponOrderPartialReturnOfOneLineOfTwo() {
        // Order: line A (RM30 × 2 = 60) + line B (RM40 × 1 = 40) → subtotal 100.
        // 10% coupon → discount 10; tax = (100-10) × 0.06 = 5.40; shipping 8 (excluded).
        // Return 1 unit of A → returnedGoods = 30.
        // refund = 30 × (100 − 10 + 5.40) / 100 = 30 × 95.40 / 100 = 28.62.
        BigDecimal refund = ReturnRefundCalculator.proportionalRefund(
                new BigDecimal("30.00"), new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("5.40"));
        assertThat(refund).isEqualByComparingTo("28.62");
    }

    @Test
    void fullReturnRefundsAllGoodsButNotShipping() {
        // Return everything (goods 100) of a no-discount order, tax 6 → refund 106.00 (shipping excluded).
        BigDecimal refund = ReturnRefundCalculator.proportionalRefund(
                new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("0.00"), new BigDecimal("6.00"));
        assertThat(refund).isEqualByComparingTo("106.00");
    }

    @Test
    void zeroSubtotalRefundsZero() {
        assertThat(ReturnRefundCalculator.proportionalRefund(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)).isEqualByComparingTo("0.00");
    }
}
