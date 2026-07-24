package com.sakai.backend.user;

import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.user.dto.AddressRequest;
import com.sakai.backend.user.dto.AddressResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Address book operations, always scoped to the owning user.
 */
@Service
public class AddressService {

    private final AddressRepository addressRepository;

    public AddressService(AddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(UUID userId) {
        return addressRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(AddressResponse::from)
                .toList();
    }

    @Transactional
    public AddressResponse create(UUID userId, AddressRequest request) {
        Address address = new Address();
        address.setUserId(userId);
        apply(address, request);
        Address saved = addressRepository.save(address);
        clearOtherDefaults(userId, saved);
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse update(UUID userId, UUID addressId, AddressRequest request) {
        Address address = requireOwned(userId, addressId);
        apply(address, request);
        Address saved = addressRepository.save(address);
        clearOtherDefaults(userId, saved);
        return AddressResponse.from(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID addressId) {
        addressRepository.delete(requireOwned(userId, addressId));
    }

    private Address requireOwned(UUID userId, UUID addressId) {
        return addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Address not found"));
    }

    private void apply(Address address, AddressRequest request) {
        address.setRecipientName(request.recipientName());
        address.setPhone(request.phone());
        address.setLine1(request.line1());
        address.setLine2(request.line2());
        address.setCity(request.city());
        address.setState(request.state());
        address.setPostcode(request.postcode());
        address.setCountry(request.country());
        address.setDefaultShipping(request.defaultShipping());
        address.setDefaultBilling(request.defaultBilling());
    }

    /** Ensures at most one default-shipping and one default-billing address per user. */
    private void clearOtherDefaults(UUID userId, Address current) {
        if (!current.isDefaultShipping() && !current.isDefaultBilling()) {
            return;
        }
        for (Address other : addressRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            if (other.getId().equals(current.getId())) {
                continue;
            }
            boolean changed = false;
            if (current.isDefaultShipping() && other.isDefaultShipping()) {
                other.setDefaultShipping(false);
                changed = true;
            }
            if (current.isDefaultBilling() && other.isDefaultBilling()) {
                other.setDefaultBilling(false);
                changed = true;
            }
            if (changed) {
                addressRepository.save(other);
            }
        }
    }
}
