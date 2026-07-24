package com.sakai.backend.user.dto;

import jakarta.validation.constraints.NotBlank;

public record AddressRequest(
        @NotBlank(message = "Recipient name is required") String recipientName,
        @NotBlank(message = "Phone is required") String phone,
        @NotBlank(message = "Address line 1 is required") String line1,
        String line2,
        @NotBlank(message = "City is required") String city,
        @NotBlank(message = "State is required") String state,
        @NotBlank(message = "Postcode is required") String postcode,
        @NotBlank(message = "Country is required") String country,
        boolean defaultShipping,
        boolean defaultBilling) {
}
