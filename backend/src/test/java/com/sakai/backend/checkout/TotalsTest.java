package com.sakai.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.checkout.CheckoutCalculator.Line;
import com.sakai.backend.checkout.CheckoutCalculator.Totals;
import com.sakai.backend.promotion.CouponType;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Spec 5.8: totals asserted to the sen, including the awkward
 * "three items at RM 33.33 with a 15% coupon" case.
 */
class TotalsTest {

    private final CheckoutCalculator calculator = new CheckoutCalculator();
    private static final BigDecimal TAX_RATE = new BigDecimal("0.06");

    @Test
    void threeItemsAt3333WithFifteenPercentCoupon() {
        List<Line> lines = List.of(
                new Line(new BigDecimal("33.33"), 1, 300),
                new Line(new BigDecimal("33.33"), 1, 300),
                new Line(new BigDecimal("33.33"), 1, 300));

        BigDecimal subtotal = calculator.subtotal(lines);
        BigDecimal discount = calculator.computeDiscount(CouponType.PERCENT, new BigDecimal("15"), null, subtotal);
        Totals totals = calculator.calculate(lines, discount, new BigDecimal("8.00"), TAX_RATE);

        assertThat(totals.subtotal()).isEqualByComparingTo("99.99");   // 3 * 33.33
        assertThat(totals.discountTotal()).isEqualByComparingTo("15.00"); // 14.9985 -> 15.00
        assertThat(totals.taxTotal()).isEqualByComparingTo("5.10");    // (99.99-15.00)*0.06 = 5.0994 -> 5.10
        assertThat(totals.shippingTotal()).isEqualByComparingTo("8.00");
        assertThat(totals.grandTotal()).isEqualByComparingTo("98.09"); // 99.99-15.00+5.10+8.00
    }

    @Test
    void fixedCouponIsCappedAtSubtotal() {
        List<Line> lines = List.of(new Line(new BigDecimal("10.00"), 1, 100));
        BigDecimal discount = calculator.computeDiscount(CouponType.FIXED, new BigDecimal("20.00"), null, calculator.subtotal(lines));
        Totals totals = calculator.calculate(lines, discount, BigDecimal.ZERO, TAX_RATE);

        assertThat(totals.subtotal()).isEqualByComparingTo("10.00");
        assertThat(totals.discountTotal()).isEqualByComparingTo("10.00"); // capped at subtotal
        assertThat(totals.taxTotal()).isEqualByComparingTo("0.00");
        assertThat(totals.grandTotal()).isEqualByComparingTo("0.00");
    }

    @Test
    void percentDiscountIsCappedAtMaxDiscount() {
        BigDecimal subtotal = new BigDecimal("500.00");
        // 10% of 500 = 50, but max discount is 30.
        BigDecimal discount = calculator.computeDiscount(CouponType.PERCENT, new BigDecimal("10"), new BigDecimal("30.00"), subtotal);
        assertThat(discount).isEqualByComparingTo("30.00");
    }

    @Test
    void taxAppliesToSubtotalMinusDiscountOnly_notShipping() {
        List<Line> lines = List.of(new Line(new BigDecimal("100.00"), 1, 100));
        Totals totals = calculator.calculate(lines, new BigDecimal("0.00"), new BigDecimal("25.00"), TAX_RATE);
        // tax = 100.00 * 0.06 = 6.00 (shipping 25 is NOT taxed)
        assertThat(totals.taxTotal()).isEqualByComparingTo("6.00");
        assertThat(totals.grandTotal()).isEqualByComparingTo("131.00"); // 100 + 6 + 25
    }
}
