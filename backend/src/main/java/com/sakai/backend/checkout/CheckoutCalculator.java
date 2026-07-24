package com.sakai.backend.checkout;

import com.sakai.backend.promotion.CouponType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Pure order-total arithmetic (spec 5.8). All money is rounded to 2 decimals
 * HALF_UP. No I/O — trivially unit-testable to the sen.
 *
 * <pre>
 * subtotal      = sum(line.unitPrice * line.quantity)
 * discountTotal = coupon result, capped at subtotal
 * taxTotal      = round((subtotal - discountTotal) * taxRate, 2, HALF_UP)
 * shippingTotal = shipping rate for the total weight and region
 * grandTotal    = subtotal - discountTotal + taxTotal + shippingTotal
 * </pre>
 */
@Component
public class CheckoutCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record Line(BigDecimal unitPrice, int quantity, int weightGrams) {
        public BigDecimal lineTotal() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity));
        }

        public int totalWeight() {
            return weightGrams * quantity;
        }
    }

    public record Totals(BigDecimal subtotal, BigDecimal discountTotal, BigDecimal taxTotal,
                         BigDecimal shippingTotal, BigDecimal grandTotal) {
    }

    public BigDecimal subtotal(List<Line> lines) {
        return money(lines.stream().map(Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    public int totalWeight(List<Line> lines) {
        return lines.stream().mapToInt(Line::totalWeight).sum();
    }

    /** Discount for a coupon against a subtotal, capped at maxDiscount and at the subtotal itself. */
    public BigDecimal computeDiscount(CouponType type, BigDecimal value, BigDecimal maxDiscount, BigDecimal subtotal) {
        BigDecimal discount = type == CouponType.PERCENT
                ? subtotal.multiply(value).divide(HUNDRED, 2, RoundingMode.HALF_UP)
                : value;
        if (maxDiscount != null) {
            discount = discount.min(maxDiscount);
        }
        return money(discount.min(subtotal).max(BigDecimal.ZERO));
    }

    public Totals calculate(List<Line> lines, BigDecimal discount, BigDecimal shipping, BigDecimal taxRate) {
        BigDecimal subtotal = subtotal(lines);
        BigDecimal discountTotal = money((discount == null ? BigDecimal.ZERO : discount).min(subtotal).max(BigDecimal.ZERO));
        BigDecimal taxableBase = subtotal.subtract(discountTotal);
        BigDecimal taxTotal = money(taxableBase.multiply(taxRate));
        BigDecimal shippingTotal = money(shipping == null ? BigDecimal.ZERO : shipping);
        BigDecimal grandTotal = money(subtotal.subtract(discountTotal).add(taxTotal).add(shippingTotal));
        return new Totals(subtotal, discountTotal, taxTotal, shippingTotal, grandTotal);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
