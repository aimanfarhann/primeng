package com.sakai.backend.payment;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, UUID> {

    boolean existsByProviderEventId(String providerEventId);

    Optional<PaymentWebhookEvent> findByProviderEventId(String providerEventId);
}
