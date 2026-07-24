package com.sakai.backend.inventory;

import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.common.exception.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Back-in-stock subscriptions. Idempotent per (variant, email): a repeat
 * subscribe re-arms an existing (already-fired) alert rather than duplicating it.
 */
@Service
public class StockAlertService {

    private final StockAlertRepository alertRepository;
    private final ProductVariantRepository variantRepository;

    public StockAlertService(StockAlertRepository alertRepository, ProductVariantRepository variantRepository) {
        this.alertRepository = alertRepository;
        this.variantRepository = variantRepository;
    }

    @Transactional
    public void subscribe(UUID variantId, String email) {
        variantRepository.findById(variantId)
                .orElseThrow(() -> new NotFoundException("Variant not found"));
        String normalized = email.trim().toLowerCase();
        alertRepository.findByVariantIdAndEmail(variantId, normalized).ifPresentOrElse(
                existing -> {
                    existing.resubscribe();
                    alertRepository.save(existing);
                },
                () -> alertRepository.save(new StockAlert(variantId, normalized)));
    }
}
