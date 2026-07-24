package com.sakai.backend.review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    Optional<Review> findByProductIdAndUserId(UUID productId, UUID userId);

    Page<Review> findByProductIdAndStatusOrderByCreatedAtDesc(UUID productId, ReviewStatus status, Pageable pageable);

    List<Review> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Page<Review> findByStatusOrderByCreatedAtAsc(ReviewStatus status, Pageable pageable);

    long countByProductIdAndStatus(UUID productId, ReviewStatus status);

    @Query("select coalesce(avg(r.rating), 0) from Review r "
            + "where r.productId = :productId and r.status = com.sakai.backend.review.ReviewStatus.APPROVED")
    double averageApprovedRating(@Param("productId") UUID productId);

    /** Approved rating breakdown as [rating, count] rows. */
    @Query("select r.rating as rating, count(r) as count from Review r "
            + "where r.productId = :productId and r.status = com.sakai.backend.review.ReviewStatus.APPROVED "
            + "group by r.rating")
    List<Object[]> approvedRatingBreakdown(@Param("productId") UUID productId);
}
