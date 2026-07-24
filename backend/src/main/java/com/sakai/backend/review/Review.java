package com.sakai.backend.review;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A customer product review. Lands PENDING; only APPROVED reviews are public. An
 * author edit resets it to PENDING. Uniqueness (product, user) is enforced by the
 * DB so a customer reviews a product at most once.
 */
@Entity
@Table(name = "reviews")
public class Review extends BaseEntity {

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(nullable = false)
    private int rating;

    @Column
    private String title;

    @Column(columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReviewStatus status = ReviewStatus.PENDING;

    protected Review() {
    }

    public Review(UUID productId, UUID userId, UUID orderId, int rating, String title, String body) {
        this.productId = productId;
        this.userId = userId;
        this.orderId = orderId;
        this.rating = rating;
        this.title = title;
        this.body = body;
        this.status = ReviewStatus.PENDING;
    }

    /** Author edit: update content and send back to moderation. */
    public void edit(int rating, String title, String body) {
        this.rating = rating;
        this.title = title;
        this.body = body;
        this.status = ReviewStatus.PENDING;
    }

    public void approve() {
        this.status = ReviewStatus.APPROVED;
    }

    public void reject() {
        this.status = ReviewStatus.REJECTED;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public int getRating() {
        return rating;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public ReviewStatus getStatus() {
        return status;
    }
}
