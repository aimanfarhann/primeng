package com.sakai.backend.notification;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Renders an outbox payload into an HTML body (Thymeleaf template per type) and a
 * plain-text alternative (built from the same payload). Money and other values are
 * pre-formatted into the payload by the enqueuing hook, so templates just print.
 */
@Component
public class NotificationRenderer {

    public record Rendered(String html, String text) {
    }

    private final ITemplateEngine templateEngine;

    public NotificationRenderer(ITemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    public Rendered render(String type, Map<String, Object> payload) {
        Context context = new Context();
        payload.forEach(context::setVariable);
        String html = templateEngine.process("email/" + templateName(type), context);
        return new Rendered(html, buildText(payload));
    }

    private String templateName(String type) {
        return switch (type) {
            case "ORDER_PLACED" -> "order-placed";
            case "PAYMENT_CONFIRMED" -> "payment-confirmed";
            case "ORDER_SHIPPED" -> "order-shipped";
            case "ORDER_DELIVERED" -> "order-delivered";
            case "ORDER_REFUNDED" -> "order-refunded";
            case "BACK_IN_STOCK" -> "back-in-stock";
            case "ABANDONED_CART" -> "abandoned-cart";
            case "RETURN_REQUESTED" -> "return-requested";
            case "RETURN_APPROVED" -> "return-approved";
            case "RETURN_REFUNDED" -> "return-refunded";
            default -> throw new IllegalArgumentException("Unknown notification type: " + type);
        };
    }

    private String buildText(Map<String, Object> p) {
        StringBuilder sb = new StringBuilder();
        sb.append(p.get("heading")).append("\n\n");
        sb.append(p.get("intro")).append("\n\n");
        if (p.get("productName") != null) {
            sb.append(p.get("productName")).append('\n');
        }
        if (p.get("orderNumber") != null) {
            sb.append("Order ").append(p.get("orderNumber")).append('\n');
        }
        if (p.get("items") instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> line) {
                    sb.append("  ").append(line.get("quantity")).append(" x ").append(line.get("name"))
                            .append(" — ").append(line.get("lineTotal")).append('\n');
                }
            }
        }
        if (p.get("subtotal") != null) {
            sb.append("Subtotal: ").append(p.get("subtotal")).append('\n');
            if (p.get("discountTotal") != null) {
                sb.append("Discount: -").append(p.get("discountTotal")).append('\n');
            }
            sb.append("Shipping: ").append(p.get("shippingTotal")).append('\n');
            sb.append("Tax: ").append(p.get("taxTotal")).append('\n');
            sb.append("Total: ").append(p.get("grandTotal")).append('\n');
        }
        if (p.get("carrier") != null) {
            sb.append("\nCarrier: ").append(p.get("carrier"))
                    .append("   Tracking: ").append(p.get("trackingNumber")).append('\n');
        }
        if (p.get("refundAmount") != null) {
            sb.append("\nRefund: ").append(p.get("refundAmount")).append('\n');
        }
        for (String key : new String[] {"link", "lookupLink"}) {
            if (p.get(key) != null) {
                sb.append('\n').append(p.get(key)).append('\n');
            }
        }
        sb.append("\n— ").append(p.getOrDefault("storeName", "Sakai Store")).append('\n');
        return sb.toString();
    }
}
