package com.sakai.backend.returns;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A customer return request against a delivered order. Status is driven by {@link ReturnStateMachine} only. */
@Entity
@Table(name = "return_requests")
public class ReturnRequest extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReturnStatus status = ReturnStatus.REQUESTED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReturnReason reason;

    @Column(name = "customer_note", columnDefinition = "text")
    private String customerNote;

    @Column(name = "admin_note", columnDefinition = "text")
    private String adminNote;

    @Column(name = "refund_amount", precision = 19, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    protected ReturnRequest() {
    }

    public ReturnRequest(UUID orderId, ReturnReason reason, String customerNote) {
        this.orderId = orderId;
        this.reason = reason;
        this.customerNote = customerNote;
        this.status = ReturnStatus.REQUESTED;
        this.requestedAt = Instant.now();
    }

    /** Only the return state machine should call this. */
    void applyStatus(ReturnStatus newStatus) {
        this.status = newStatus;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public ReturnStatus getStatus() {
        return status;
    }

    public ReturnReason getReason() {
        return reason;
    }

    public String getCustomerNote() {
        return customerNote;
    }

    public String getAdminNote() {
        return adminNote;
    }

    public void setAdminNote(String adminNote) {
        this.adminNote = adminNote;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(BigDecimal refundAmount) {
        this.refundAmount = refundAmount;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }
}
