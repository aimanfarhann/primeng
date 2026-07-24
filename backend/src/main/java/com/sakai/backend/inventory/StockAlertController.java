package com.sakai.backend.inventory;

import com.sakai.backend.common.exception.BadRequestException;
import jakarta.validation.constraints.Email;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Back-in-stock "notify me" subscription. Public: guests supply an email; a
 * signed-in customer's email is used automatically.
 */
@RestController
public class StockAlertController {

    private final StockAlertService alertService;

    public StockAlertController(StockAlertService alertService) {
        this.alertService = alertService;
    }

    public record SubscribeRequest(@Email String email) {
    }

    @PostMapping("/api/variants/{variantId}/stock-alerts")
    @ResponseStatus(HttpStatus.CREATED)
    public void subscribe(@PathVariable UUID variantId,
                          @RequestBody(required = false) SubscribeRequest request,
                          Authentication authentication) {
        alertService.subscribe(variantId, resolveEmail(request, authentication));
    }

    private String resolveEmail(SubscribeRequest request, Authentication authentication) {
        if (request != null && request.email() != null && !request.email().isBlank()) {
            return request.email();
        }
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getName() != null && !"anonymousUser".equals(authentication.getName())) {
            return authentication.getName(); // the principal is the user's email
        }
        throw new BadRequestException("An email is required to subscribe");
    }
}
