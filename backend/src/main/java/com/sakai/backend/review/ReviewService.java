package com.sakai.backend.review;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.exception.ForbiddenException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.review.dto.ReviewDtos.AdminReviewResponse;
import com.sakai.backend.review.dto.ReviewDtos.RatingSummary;
import com.sakai.backend.review.dto.ReviewDtos.ReviewRequest;
import com.sakai.backend.review.dto.ReviewDtos.ReviewResponse;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reviews: verified-purchaser gate, one-per-product uniqueness, moderation, and
 * transactionally-maintained rating aggregates on the product.
 *
 * <p>Verified purchaser rule (recorded in docs/DECISIONS.md): the user must have a
 * DELIVERED order for the product, or a PAID order for it placed more than
 * {@value #PAID_GRACE_DAYS} days ago.
 */
@Service
public class ReviewService {

    private static final int PAID_GRACE_DAYS = 14;

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public ReviewService(ReviewRepository reviewRepository, ProductRepository productRepository,
                         OrderRepository orderRepository, UserRepository userRepository) {
        this.reviewRepository = reviewRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ReviewResponse create(UUID userId, UUID productId, ReviewRequest request) {
        productRepository.findById(productId).orElseThrow(() -> new NotFoundException("Product not found"));
        Instant cutoff = Instant.now().minus(Duration.ofDays(PAID_GRACE_DAYS));
        if (!orderRepository.hasQualifyingPurchase(userId, productId, cutoff)) {
            throw new ForbiddenException("You can only review a product you have purchased");
        }
        if (reviewRepository.findByProductIdAndUserId(productId, userId).isPresent()) {
            throw new ConflictException("You have already reviewed this product");
        }
        Review review = reviewRepository.save(
                new Review(productId, userId, null, request.rating(), request.title(), request.body()));
        return toResponse(review);
    }

    @Transactional
    public ReviewResponse update(UUID userId, UUID reviewId, ReviewRequest request) {
        Review review = requireOwned(userId, reviewId);
        review.edit(request.rating(), request.title(), request.body()); // resets to PENDING
        reviewRepository.save(review);
        recomputeAggregates(review.getProductId()); // it may have been APPROVED before the edit
        return toResponse(review);
    }

    @Transactional
    public void delete(UUID userId, UUID reviewId) {
        Review review = requireOwned(userId, reviewId);
        UUID productId = review.getProductId();
        reviewRepository.delete(review);
        recomputeAggregates(productId);
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> listForProduct(UUID productId, Pageable pageable) {
        return reviewRepository.findByProductIdAndStatusOrderByCreatedAtDesc(productId, ReviewStatus.APPROVED, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public RatingSummary ratingSummary(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Product not found"));
        Map<Integer, Long> breakdown = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            breakdown.put(star, 0L);
        }
        for (Object[] row : reviewRepository.approvedRatingBreakdown(productId)) {
            breakdown.put((Integer) row[0], (Long) row[1]);
        }
        return new RatingSummary(product.getRatingAverage(), product.getRatingCount(), breakdown);
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> listForUser(UUID userId) {
        return reviewRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toResponse).toList();
    }

    // ---- Admin moderation ----

    @Transactional(readOnly = true)
    public Page<AdminReviewResponse> listByStatus(ReviewStatus status, Pageable pageable) {
        return reviewRepository.findByStatusOrderByCreatedAtAsc(status, pageable).map(this::toAdminResponse);
    }

    @Transactional
    public void approve(UUID reviewId) {
        moderate(reviewId, true);
    }

    @Transactional
    public void reject(UUID reviewId) {
        moderate(reviewId, false);
    }

    private void moderate(UUID reviewId, boolean approve) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Review not found"));
        if (approve) {
            review.approve();
        } else {
            review.reject();
        }
        reviewRepository.save(review);
        recomputeAggregates(review.getProductId());
    }

    /**
     * Recomputes count + average over APPROVED reviews and stores them on the
     * product. Package-private so {@link ReviewSeeder} reuses the one definition
     * of the aggregate rather than copying it.
     */
    void recomputeAggregates(UUID productId) {
        long count = reviewRepository.countByProductIdAndStatus(productId, ReviewStatus.APPROVED);
        double average = count == 0 ? 0.0 : reviewRepository.averageApprovedRating(productId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Product not found"));
        product.setRatingCount((int) count);
        product.setRatingAverage(BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP));
        productRepository.save(product);
    }

    private Review requireOwned(UUID userId, UUID reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Review not found"));
        if (!review.getUserId().equals(userId)) {
            // Do not reveal that someone else's review exists.
            throw new NotFoundException("Review not found");
        }
        return review;
    }

    private ReviewResponse toResponse(Review review) {
        String authorName = userRepository.findById(review.getUserId()).map(User::getName).orElse("Customer");
        return new ReviewResponse(review.getId(), review.getRating(), review.getTitle(), review.getBody(),
                review.getStatus().name(), authorName, true, review.getCreatedAt());
    }

    private AdminReviewResponse toAdminResponse(Review review) {
        String productName = productRepository.findById(review.getProductId()).map(Product::getName).orElse("?");
        String authorEmail = userRepository.findById(review.getUserId()).map(User::getEmail).orElse("?");
        return new AdminReviewResponse(review.getId(), review.getProductId(), productName, authorEmail,
                review.getRating(), review.getTitle(), review.getBody(), review.getStatus().name(),
                review.getCreatedAt());
    }
}
