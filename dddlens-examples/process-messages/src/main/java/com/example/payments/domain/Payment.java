package com.example.payments.domain;

/**
 * A payment of an order.
 *
 * @param orderId the order
 * @param amount  amount in cent
 */
public record Payment(String orderId, long amount) {
}
