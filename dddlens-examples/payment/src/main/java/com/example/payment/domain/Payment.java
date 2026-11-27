package com.example.payment.domain;

/**
 * Payment of an order.
 *
 * @param id     identity
 * @param order  reference of the paid order
 * @param amount amount in cent
 */
public record Payment(PaymentId id, String order, long amount) {

    /**
     * Checks the amount.
     *
     * @param id     identity
     * @param order  order reference
     * @param amount amount in cent, positive
     */
    public Payment {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }
}
