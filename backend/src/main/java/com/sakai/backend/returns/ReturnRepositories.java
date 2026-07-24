package com.sakai.backend.returns;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositories for the returns aggregate (grouped for brevity). */
final class ReturnRepositories {
    private ReturnRepositories() {
    }
}

interface ReturnRequestRepository extends JpaRepository<ReturnRequest, UUID> {
    List<ReturnRequest> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    Page<ReturnRequest> findByStatusOrderByCreatedAtDesc(ReturnStatus status, Pageable pageable);

    Page<ReturnRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

interface ReturnRequestItemRepository extends JpaRepository<ReturnRequestItem, UUID> {
    List<ReturnRequestItem> findByReturnRequestId(UUID returnRequestId);

    List<ReturnRequestItem> findByOrderItemId(UUID orderItemId);
}

interface ReturnStatusHistoryRepository extends JpaRepository<ReturnStatusHistory, UUID> {
    List<ReturnStatusHistory> findByReturnRequestIdOrderByCreatedAtAsc(UUID returnRequestId);
}
