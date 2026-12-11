package com.example.shop.domain;

/**
 * An order.
 *
 * @param id     identity
 * @param amount amount in cents
 */
public record Order(OrderId id, long amount) {
}
