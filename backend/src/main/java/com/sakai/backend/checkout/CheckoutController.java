package com.sakai.backend.checkout;

import com.sakai.backend.cart.Cart;
import com.sakai.backend.cart.CartResolver;
import com.sakai.backend.checkout.dto.CheckoutDtos.CheckoutSummary;
import com.sakai.backend.checkout.dto.CheckoutDtos.SessionRequest;
import com.sakai.backend.checkout.dto.CheckoutDtos.ShippingOptionResponse;
import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.shipping.Region;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkout")
public class CheckoutController {

    private final CheckoutService checkoutService;
    private final CartResolver cartResolver;

    public CheckoutController(CheckoutService checkoutService, CartResolver cartResolver) {
        this.checkoutService = checkoutService;
        this.cartResolver = cartResolver;
    }

    @GetMapping("/shipping-options")
    public List<ShippingOptionResponse> shippingOptions(@RequestParam String region, HttpServletRequest request) {
        Cart cart = cartResolver.resolve(request);
        return checkoutService.shippingOptions(cart, parseRegion(region));
    }

    /** Previews totals and shipping for the current cart. */
    @PostMapping("/session")
    public CheckoutSummary session(@Valid @RequestBody SessionRequest body, HttpServletRequest request) {
        Cart cart = cartResolver.resolve(request);
        return checkoutService.preview(cart, parseRegion(body.region()), body.couponCode(), body.shippingRateId(),
                cartResolver.currentUserId());
    }

    private Region parseRegion(String region) {
        try {
            return Region.valueOf(region.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown shipping region: " + region);
        }
    }
}
