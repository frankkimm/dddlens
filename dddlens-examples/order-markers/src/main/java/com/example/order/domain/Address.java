package com.example.order.domain;

import io.domainlifecycles.domain.types.ValueObject;

/**
 * Shipping address.
 *
 * @param street street and number
 * @param city   city
 */
public record Address(String street, String city) implements ValueObject {
}
