package com.sakai.backend.order.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AdminOrderDtos {

    private AdminOrderDtos() {
    }

    public record OrderAdminSummary(
            String orderNumber,
            String customerEmail,
            String status,
            BigDecimal grandTotal,
            String currency,
            Instant placedAt) {
    }

    public record StatusHistoryEntry(String fromStatus, String toStatus, String changedBy, String reason, Instant at) {
    }

    public record OrderItemLine(String sku, String productName, Map<String, String> attributes,
                                BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
    }

    public record OrderAdminDetail(
            UUID id,
            String orderNumber,
            String customerEmail,
            String status,
            String paymentStatus,
            BigDecimal subtotal,
            BigDecimal discountTotal,
            BigDecimal shippingTotal,
            BigDecimal taxTotal,
            BigDecimal grandTotal,
            String currency,
            String couponCode,
            Instant placedAt,
            String carrier,
            String trackingNumber,
            List<OrderItemLine> items,
            List<StatusHistoryEntry> history,
            List<String> allowedTransitions) {
    }

    public record TransitionRequest(@NotBlank String targetStatus, String reason,
                                    String carrier, String trackingNumber) {
    }

    /** Refund options: whether to return ordered quantities to stock, and a reason for the audit trail. */
    public record RefundRequest(boolean restock, String reason) {
    }
}
