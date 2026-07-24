package com.sakai.backend.payment;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(nullable = false, length = 64)
    private String provider;

    @Column(name = "provider_payment_id")
    private String providerPaymentId;

    @Column(length = 64)
    private String method;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 8)
    private String currency = "MYR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", columnDefinition = "jsonb")
    private Map<String, String> rawPayload = new HashMap<>();

    @Column(name = "paid_at")
    private Instant paidAt;

    protected Payment() {
    }

    public Payment(UUID orderId, String provider, BigDecimal amount, String currency, String idempotencyKey) {
        this.orderId = orderId;
        this.provider = provider;
        this.amount = amount;
        this.currency = currency;
        this.idempotencyKey = idempotencyKey;
        this.status = PaymentStatus.PENDING;
    }

    public void markPaid(String providerPaymentId, String method, Map<String, String> payload) {
        this.status = PaymentStatus.PAID;
        this.providerPaymentId = providerPaymentId;
        this.method = method;
        this.paidAt = Instant.now();
        if (payload != null) {
            this.rawPayload = payload;
        }
    }

    public void markFailed(Map<String, String> payload) {
        this.status = PaymentStatus.FAILED;
        if (payload != null) {
            this.rawPayload = payload;
        }
    }

    public void markRefunded() {
        this.status = PaymentStatus.REFUNDED;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getProvider() {
        return provider;
    }

    public void setProviderPaymentId(String providerPaymentId) {
        this.providerPaymentId = providerPaymentId;
    }

    public String getProviderPaymentId() {
        return providerPaymentId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Instant getPaidAt() {
        return paidAt;
    }
}
