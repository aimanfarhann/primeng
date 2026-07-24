package com.sakai.backend.checkout.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CheckoutDtos {

    private CheckoutDtos() {
    }

    public record AddressInput(
            @NotBlank String recipientName,
            @NotBlank String phone,
            @NotBlank String line1,
            String line2,
            @NotBlank String city,
            @NotBlank String state,
            @NotBlank String postcode,
            @NotBlank String country) {
    }

    public record ShippingOptionResponse(UUID id, String name, BigDecimal price, int estimatedDays) {
    }

    public record SessionRequest(
            @NotBlank String region,
            String couponCode,
            UUID shippingRateId) {
    }

    public record CheckoutSummary(
            BigDecimal subtotal,
            BigDecimal discountTotal,
            BigDecimal shippingTotal,
            BigDecimal taxTotal,
            BigDecimal grandTotal,
            String appliedCoupon,
            int totalWeightGrams,
            List<ShippingOptionResponse> shippingOptions) {
    }

    public record PlaceOrderRequest(
            @NotNull @Valid AddressInput shippingAddress,
            @Valid AddressInput billingAddress,
            @NotBlank String region,          // WEST_MY | EAST_MY
            UUID shippingRateId,
            String couponCode,
            String customerEmail,             // required for guest checkout
            String notes) {
    }

    public record OrderItemResponse(
            UUID id,
            UUID variantId,
            String sku,
            String productName,
            Map<String, String> attributes,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal) {
    }

    public record OrderResponse(
            String orderNumber,
            String status,
            String customerEmail,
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
            List<OrderItemResponse> items,
            String paymentRedirectUrl) {
    }
}
