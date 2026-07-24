package com.sakai.backend.order;

/**
 * A frozen copy of an address stored on the order (not a foreign key), so later
 * edits to the customer's address book never change historical orders.
 */
public record AddressSnapshot(
        String recipientName,
        String phone,
        String line1,
        String line2,
        String city,
        String state,
        String postcode,
        String country) {
}
