package com.example.billing.application;

import com.example.billing.domain.Payment;

/**
 * Stores payments.
 */
public interface Payments {

    /**
     * Stores a payment.
     *
     * @param payment the payment
     */
    void save(Payment payment);
}
