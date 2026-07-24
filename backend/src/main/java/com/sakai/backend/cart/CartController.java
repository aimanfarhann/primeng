package com.sakai.backend.cart;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.cart.dto.CartDtos.AddToCartRequest;
import com.sakai.backend.cart.dto.CartDtos.CartResponse;
import com.sakai.backend.cart.dto.CartDtos.UpdateQuantityRequest;
import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cart API. Works for authenticated users (their cart) and guests (a cart keyed
 * by the {@code X-Cart-Session} header).
 */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private static final String SESSION_HEADER = "X-Cart-Session";

    private final CartService cartService;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;

    public CartController(CartService cartService, UserRepository userRepository, CurrentUserProvider currentUserProvider) {
        this.cartService = cartService;
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public CartResponse getCart(HttpServletRequest request) {
        return cartService.toResponse(resolveCart(request));
    }

    @PostMapping("/items")
    public CartResponse addItem(@Valid @RequestBody AddToCartRequest request, HttpServletRequest httpRequest) {
        Cart cart = resolveCart(httpRequest);
        cartService.addItem(cart, request.variantId(), request.quantity());
        return cartService.toResponse(cart);
    }

    @PatchMapping("/items/{id}")
    public CartResponse updateItem(@PathVariable UUID id, @Valid @RequestBody UpdateQuantityRequest request,
                                   HttpServletRequest httpRequest) {
        Cart cart = resolveCart(httpRequest);
        cartService.updateItem(cart, id, request.quantity());
        return cartService.toResponse(cart);
    }

    @DeleteMapping("/items/{id}")
    public CartResponse removeItem(@PathVariable UUID id, HttpServletRequest httpRequest) {
        Cart cart = resolveCart(httpRequest);
        cartService.removeItem(cart, id);
        return cartService.toResponse(cart);
    }

    /** Called after login to merge a guest cart into the user's cart. */
    @PostMapping("/merge")
    public CartResponse merge(@RequestHeader(name = SESSION_HEADER, required = false) String sessionToken) {
        UUID userId = currentUserProvider.require().getId();
        cartService.mergeGuestIntoUser(sessionToken, userId);
        return cartService.toResponse(cartService.getOrCreateForUser(userId));
    }

    private Cart resolveCart(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean authenticated = auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
        if (authenticated) {
            UUID userId = userRepository.findByEmail(auth.getName())
                    .orElseThrow(() -> new BadRequestException("Authenticated user not found"))
                    .getId();
            return cartService.getOrCreateForUser(userId);
        }
        String sessionToken = request.getHeader(SESSION_HEADER);
        if (sessionToken == null || sessionToken.isBlank()) {
            throw new BadRequestException("Missing " + SESSION_HEADER + " header for guest cart");
        }
        return cartService.getOrCreateForSession(sessionToken);
    }
}
