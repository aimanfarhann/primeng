package com.sakai.backend.inventory;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.notification.NotificationService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * On a {@link StockReplenishedEvent}, notifies everyone waiting on that variant
 * (once each) via the notification outbox, then marks their alerts SENT. Runs in
 * the replenishing mutation's transaction, so alerts + queued emails commit with
 * the stock change.
 */
@Component
public class StockAlertListener {

    private final StockAlertRepository alertRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final NotificationService notificationService;
    private final String storeName;
    private final String frontendBaseUrl;

    public StockAlertListener(StockAlertRepository alertRepository, ProductVariantRepository variantRepository,
                              ProductRepository productRepository, NotificationService notificationService,
                              @Value("${app.notifications.store-name:Sakai Store}") String storeName,
                              @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.alertRepository = alertRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.notificationService = notificationService;
        this.storeName = storeName;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @EventListener
    public void onReplenished(StockReplenishedEvent event) {
        List<StockAlert> waiting = alertRepository.findByVariantIdAndStatus(event.variantId(), StockAlert.Status.WAITING);
        if (waiting.isEmpty()) {
            return;
        }
        ProductVariant variant = variantRepository.findById(event.variantId()).orElse(null);
        Product product = variant == null ? null : productRepository.findById(variant.getProductId()).orElse(null);
        String productName = product != null ? product.getName() : "An item you wanted";
        String link = product != null ? frontendBaseUrl + "/shop/" + product.getSlug() : frontendBaseUrl + "/shop";

        for (StockAlert alert : waiting) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("storeName", storeName);
            payload.put("heading", "Back in stock");
            payload.put("intro", "Good news — an item you were watching is available again.");
            payload.put("productName", productName);
            payload.put("link", link);
            notificationService.enqueue("BACK_IN_STOCK", alert.getEmail(), productName + " is back in stock", payload);
            alert.markSent();
            alertRepository.save(alert);
        }
    }
}
