package com.example.order.domain;

import io.domainlifecycles.domain.types.Identity;

/**
 * Identity of an order line (DomainLifeCycles marker).
 *
 * @param value the value
 */
public record OrderLineId(String value) implements Identity<String> {
}
