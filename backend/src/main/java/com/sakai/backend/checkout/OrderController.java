package com.sakai.backend.checkout;

import com.sakai.backend.cart.Cart;
import com.sakai.backend.cart.CartResolver;
import com.sakai.backend.checkout.dto.CheckoutDtos.OrderResponse;
import com.sakai.backend.checkout.dto.CheckoutDtos.PlaceOrderRequest;
import com.sakai.backend.idempotency.IdempotencyService;
import com.sakai.backend.idempotency.IdempotencyService.StoredResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Order placement. Requires an {@code Idempotency-Key} (spec 5.5): a replay with
 * the same body returns the original response with 200; a different body under
 * the same key is a 422.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final String SCOPE = "orders";

    private final CheckoutService checkoutService;
    private final CartResolver cartResolver;
    private final IdempotencyService idempotencyService;

    public OrderController(CheckoutService checkoutService, CartResolver cartResolver,
                           IdempotencyService idempotencyService) {
        this.checkoutService = checkoutService;
        this.cartResolver = cartResolver;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping
    public ResponseEntity<?> placeOrder(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PlaceOrderRequest request,
            HttpServletRequest httpRequest) {

        String requestHash = idempotencyService.hash(request);
        Optional<StoredResponse> replay = idempotencyService.findReplay(idempotencyKey, SCOPE, requestHash);
        if (replay.isPresent()) {
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(replay.get().body());
        }

        Cart cart = cartResolver.resolve(httpRequest);
        OrderResponse response = checkoutService.placeOrder(
                cart, request, cartResolver.currentUserId(), cartResolver.currentUserEmail());

        idempotencyService.save(idempotencyKey, SCOPE, requestHash, HttpStatus.CREATED.value(),
                idempotencyService.serialize(response));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
