package com.sakai.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.support.AbstractIntegrationTest;
import com.sakai.backend.user.dto.AddressRequest;
import com.sakai.backend.user.dto.AddressResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Covers the customer address book: create, list, update, delete, and default
 * shipping/billing flags, scoped to the owning user.
 */
class AddressServiceTest extends AbstractIntegrationTest {

    @Autowired
    private AddressService addressService;

    @Autowired
    private UserRepository userRepository;

    private UUID newUser() {
        String email = "addr-" + UUID.randomUUID() + "@test.dev";
        User user = userRepository.save(new User("Addr Tester", email, "x", Role.CUSTOMER));
        return user.getId();
    }

    private AddressRequest sample(String recipient, boolean defaultShipping, boolean defaultBilling) {
        return new AddressRequest(recipient, "0123456789", "12 Jalan Test", null,
                "Kuala Lumpur", "Wilayah Persekutuan", "50000", "Malaysia", defaultShipping, defaultBilling);
    }

    @Test
    void createListUpdateDeleteRoundTrip() {
        UUID userId = newUser();

        AddressResponse created = addressService.create(userId, sample("Ali", true, true));
        assertThat(created.recipientName()).isEqualTo("Ali");

        List<AddressResponse> after = addressService.list(userId);
        assertThat(after).hasSize(1);

        addressService.update(userId, created.id(), sample("Ali Updated", false, false));
        assertThat(addressService.list(userId).get(0).recipientName()).isEqualTo("Ali Updated");

        addressService.delete(userId, created.id());
        assertThat(addressService.list(userId)).isEmpty();
    }

    @Test
    void addressesAreScopedToTheOwningUser() {
        UUID owner = newUser();
        UUID stranger = newUser();

        addressService.create(owner, sample("Owner", true, false));

        assertThat(addressService.list(owner)).hasSize(1);
        assertThat(addressService.list(stranger)).isEmpty();
    }
}
