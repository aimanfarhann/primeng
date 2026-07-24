package com.sakai.backend.cart;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the active cart and current user for both authenticated users and
 * guests (via the {@code X-Cart-Session} header).
 */
@Component
public class CartResolver {

    public static final String SESSION_HEADER = "X-Cart-Session";

    private final CartService cartService;
    private final UserRepository userRepository;

    public CartResolver(CartService cartService, UserRepository userRepository) {
        this.cartService = cartService;
        this.userRepository = userRepository;
    }

    public Cart resolve(HttpServletRequest request) {
        Optional<User> user = currentUser();
        if (user.isPresent()) {
            return cartService.getOrCreateForUser(user.get().getId());
        }
        String sessionToken = request.getHeader(SESSION_HEADER);
        if (sessionToken == null || sessionToken.isBlank()) {
            throw new BadRequestException("Missing " + SESSION_HEADER + " header for guest checkout");
        }
        return cartService.getOrCreateForSession(sessionToken);
    }

    public UUID currentUserId() {
        return currentUser().map(User::getId).orElse(null);
    }

    public String currentUserEmail() {
        return currentUser().map(User::getEmail).orElse(null);
    }

    public Optional<User> currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return userRepository.findByEmail(auth.getName());
    }
}
