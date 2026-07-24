package com.sakai.backend.user.dto;

import com.sakai.backend.user.Address;
import java.util.UUID;

public record AddressResponse(
        UUID id,
        String recipientName,
        String phone,
        String line1,
        String line2,
        String city,
        String state,
        String postcode,
        String country,
        boolean defaultShipping,
        boolean defaultBilling) {

    public static AddressResponse from(Address address) {
        return new AddressResponse(
                address.getId(),
                address.getRecipientName(),
                address.getPhone(),
                address.getLine1(),
                address.getLine2(),
                address.getCity(),
                address.getState(),
                address.getPostcode(),
                address.getCountry(),
                address.isDefaultShipping(),
                address.isDefaultBilling());
    }
}
