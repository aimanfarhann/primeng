package com.sakai.backend.inventory;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {

    Optional<InventoryItem> findByVariantId(UUID variantId);

    boolean existsByVariantId(UUID variantId);
}
