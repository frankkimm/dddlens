package com.example.order.domain;


/**
 * An order has been placed.
 *
 * @param orderId the order
 * @param total   the total
 */
public record OrderPlaced(OrderId orderId, Money total) {
}
