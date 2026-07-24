package com.sakai.backend.cart;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartRepository extends JpaRepository<Cart, UUID> {

    Optional<Cart> findFirstByUserIdAndStatus(UUID userId, CartStatus status);

    Optional<Cart> findFirstBySessionTokenAndStatus(String sessionToken, CartStatus status);
}
