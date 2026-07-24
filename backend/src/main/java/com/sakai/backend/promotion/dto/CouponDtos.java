package com.sakai.backend.promotion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.UUID;

public final class CouponDtos {

    private CouponDtos() {
    }

    public record CouponRequest(
            @NotBlank String code,
            @NotBlank String type,                       // PERCENT | FIXED
            @NotNull @PositiveOrZero BigDecimal value,
            @NotNull @PositiveOrZero BigDecimal minSubtotal,
            BigDecimal maxDiscount,
            Integer usageLimit,
            Integer perUserLimit,
            Boolean active) {
    }

    public record CouponResponse(
            UUID id,
            String code,
            String type,
            BigDecimal value,
            BigDecimal minSubtotal,
            BigDecimal maxDiscount,
            Integer usageLimit,
            int usageCount,
            Integer perUserLimit,
            boolean active) {
    }
}
