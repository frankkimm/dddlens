package com.example.billing.domain;

/**
 * Payment of an order.
 *
 * @param id     identity
 * @param amount amount in cent
 */
public record Payment(PaymentId id, long amount) {
}
