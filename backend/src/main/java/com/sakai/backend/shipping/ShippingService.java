package com.sakai.backend.shipping;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.common.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Flat-rate shipping lookup by region and total weight (deliberately stubbed
 * per spec §3).
 */
@Service
public class ShippingService {

    private final ShippingRateRepository rateRepository;

    public ShippingService(ShippingRateRepository rateRepository) {
        this.rateRepository = rateRepository;
    }

    @Transactional(readOnly = true)
    public List<ShippingRate> optionsFor(Region region, int weightGrams) {
        return rateRepository.findByRegionOrderByMinWeightGramsAsc(region).stream()
                .filter(rate -> weightGrams >= rate.getMinWeightGrams() && weightGrams <= rate.getMaxWeightGrams())
                .toList();
    }

    @Transactional(readOnly = true)
    public ShippingRate cheapestFor(Region region, int weightGrams) {
        return optionsFor(region, weightGrams).stream()
                .min((a, b) -> a.getPrice().compareTo(b.getPrice()))
                .orElseThrow(() -> new BadRequestException("No shipping option available for this region and weight"));
    }

    @Transactional(readOnly = true)
    public ShippingRate require(UUID rateId) {
        return rateRepository.findById(rateId)
                .orElseThrow(() -> new NotFoundException("Shipping rate not found"));
    }
}
