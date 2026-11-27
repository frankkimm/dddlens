package com.example.payment.application.port.in;

import com.example.payment.domain.PaymentId;

/**
 * Pays an order.
 */
public interface PayUseCase {

    /**
     * Pays.
     *
     * @param command the request
     * @return identity of the payment
     */
    PaymentId execute(PayCommand command);
}
