package com.sakai.backend.shipping;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShippingRateRepository extends JpaRepository<ShippingRate, UUID> {

    List<ShippingRate> findByRegionOrderByMinWeightGramsAsc(Region region);
}
