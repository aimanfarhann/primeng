package com.sakai.backend.wishlist;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.wishlist.dto.WishlistItemResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's wishlist. */
@RestController
@RequestMapping("/api/me/wishlist")
public class WishlistController {

    private final WishlistService wishlistService;
    private final CurrentUserProvider currentUserProvider;

    public WishlistController(WishlistService wishlistService, CurrentUserProvider currentUserProvider) {
        this.wishlistService = wishlistService;
        this.currentUserProvider = currentUserProvider;
    }

    public record AddRequest(@NotNull UUID variantId) {
    }

    @GetMapping
    public List<WishlistItemResponse> list() {
        return wishlistService.list(currentUserProvider.require().getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void add(@Valid @RequestBody AddRequest request) {
        wishlistService.add(currentUserProvider.require().getId(), request.variantId());
    }

    @DeleteMapping("/{variantId}")
    public ResponseEntity<Void> remove(@PathVariable UUID variantId) {
        wishlistService.remove(currentUserProvider.require().getId(), variantId);
        return ResponseEntity.noContent().build();
    }
}
