package com.sakai.backend.review;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.review.dto.ReviewDtos.RatingSummary;
import com.sakai.backend.review.dto.ReviewDtos.ReviewRequest;
import com.sakai.backend.review.dto.ReviewDtos.ReviewResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Product reviews. Public reads (approved reviews + rating summary); authenticated
 * writes by verified purchasers, who may also edit/delete their own review.
 */
@RestController
public class ReviewController {

    private final ReviewService reviewService;
    private final CurrentUserProvider currentUserProvider;

    public ReviewController(ReviewService reviewService, CurrentUserProvider currentUserProvider) {
        this.reviewService = reviewService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/api/products/{productId}/reviews")
    public Page<ReviewResponse> forProduct(@PathVariable UUID productId, Pageable pageable) {
        return reviewService.listForProduct(productId, pageable);
    }

    @GetMapping("/api/products/{productId}/reviews/summary")
    public RatingSummary summary(@PathVariable UUID productId) {
        return reviewService.ratingSummary(productId);
    }

    @PostMapping("/api/products/{productId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@PathVariable UUID productId, @Valid @RequestBody ReviewRequest request) {
        return reviewService.create(currentUserProvider.require().getId(), productId, request);
    }

    @PatchMapping("/api/reviews/{id}")
    public ReviewResponse update(@PathVariable UUID id, @Valid @RequestBody ReviewRequest request) {
        return reviewService.update(currentUserProvider.require().getId(), id, request);
    }

    @DeleteMapping("/api/reviews/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        reviewService.delete(currentUserProvider.require().getId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me/reviews")
    public List<ReviewResponse> myReviews() {
        return reviewService.listForUser(currentUserProvider.require().getId());
    }
}
