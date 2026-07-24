package com.sakai.backend.user;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.user.dto.AddressRequest;
import com.sakai.backend.user.dto.AddressResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The authenticated customer's address book. All operations are scoped to the
 * current user by the service layer.
 */
@RestController
@RequestMapping("/api/me/addresses")
public class AddressController {

    private final AddressService addressService;
    private final CurrentUserProvider currentUserProvider;

    public AddressController(AddressService addressService, CurrentUserProvider currentUserProvider) {
        this.addressService = addressService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public List<AddressResponse> list() {
        return addressService.list(currentUserProvider.require().getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse create(@Valid @RequestBody AddressRequest request) {
        return addressService.create(currentUserProvider.require().getId(), request);
    }

    @PatchMapping("/{id}")
    public AddressResponse update(@PathVariable UUID id, @Valid @RequestBody AddressRequest request) {
        return addressService.update(currentUserProvider.require().getId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        addressService.delete(currentUserProvider.require().getId(), id);
        return ResponseEntity.noContent().build();
    }
}
