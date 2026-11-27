package com.example.order.domain;

import io.domainlifecycles.domain.types.DomainEvent;

/**
 * An order has been placed.
 *
 * @param orderId the order
 * @param total   the total
 */
public record OrderPlaced(OrderId orderId, Money total) implements DomainEvent {
}
