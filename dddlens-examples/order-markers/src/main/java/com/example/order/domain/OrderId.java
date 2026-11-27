package com.example.order.domain;

import io.domainlifecycles.domain.types.Identity;

/**
 * Identity of an order.
 *
 * @param value the value
 */
public record OrderId(String value) implements Identity<String> {
}
