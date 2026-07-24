package com.sakai.backend.inventory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockAlertRepository extends JpaRepository<StockAlert, UUID> {

    Optional<StockAlert> findByVariantIdAndEmail(UUID variantId, String email);

    List<StockAlert> findByVariantIdAndStatus(UUID variantId, StockAlert.Status status);
}
