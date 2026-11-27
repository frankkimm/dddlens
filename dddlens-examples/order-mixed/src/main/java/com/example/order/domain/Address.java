package com.example.order.domain;


/**
 * Shipping address.
 *
 * @param street street and number
 * @param city   city
 */
public record Address(String street, String city) {
}
