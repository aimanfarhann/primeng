package com.sakai.backend.inventory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {

    Optional<InventoryItem> findByVariantId(UUID variantId);

    boolean existsByVariantId(UUID variantId);

    /** Variants whose available stock has fallen to or below their configured threshold, scarcest first. */
    @Query("select i from InventoryItem i "
            + "where (i.quantityOnHand - i.quantityReserved) <= i.lowStockThreshold "
            + "order by (i.quantityOnHand - i.quantityReserved) asc")
    List<InventoryItem> findLowStock();

    @Query("select count(i) from InventoryItem i "
            + "where (i.quantityOnHand - i.quantityReserved) <= i.lowStockThreshold")
    long countLowStock();
}
