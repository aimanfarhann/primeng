package com.sakai.backend.returns;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Proportional refund for returned goods. Rule (see docs/DECISIONS.md): the refund is
 * the returned goods' share of the order's goods value — that is
 * {@code (subtotal − discount + tax)} apportioned by
 * {@code returnedGoods / subtotal}. Shipping is never refunded. HALF_UP to the sen.
 */
final class ReturnRefundCalculator {

    private ReturnRefundCalculator() {
    }

    static BigDecimal proportionalRefund(BigDecimal returnedGoods, BigDecimal subtotal,
                                         BigDecimal discount, BigDecimal tax) {
        if (subtotal == null || subtotal.signum() == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal goodsValue = subtotal.subtract(discount).add(tax);
        return returnedGoods.multiply(goodsValue).divide(subtotal, 2, RoundingMode.HALF_UP);
    }
}
