package com.sakai.backend.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class ReviewDtos {

    private ReviewDtos() {
    }

    public record ReviewRequest(
            @Min(1) @Max(5) int rating,
            @Size(max = 255) String title,
            @Size(max = 5000) String body) {
    }

    /** Public/author view. Every review is by a verified purchaser, so the badge is always true. */
    public record ReviewResponse(
            UUID id,
            int rating,
            String title,
            String body,
            String status,
            String authorName,
            boolean verifiedPurchase,
            Instant createdAt) {
    }

    /** Aggregates shown on the product detail page. */
    public record RatingSummary(BigDecimal average, int count, Map<Integer, Long> breakdown) {
    }

    /** Admin moderation view. */
    public record AdminReviewResponse(
            UUID id,
            UUID productId,
            String productName,
            String authorEmail,
            int rating,
            String title,
            String body,
            String status,
            Instant createdAt) {
    }
}
