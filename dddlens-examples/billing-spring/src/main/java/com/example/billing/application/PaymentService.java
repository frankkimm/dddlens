package com.example.billing.application;

import com.example.billing.domain.Payment;
import com.example.billing.domain.PaymentId;

/**
 * Takes payments.
 */
public class PaymentService {

    private final Payments payments;

    /**
     * Creates the service.
     *
     * @param payments storage of the payments
     */
    public PaymentService(final Payments payments) {
        this.payments = payments;
    }

    /**
     * Takes a payment.
     *
     * @param amount the amount
     * @return key of the payment
     */
    public String pay(final long amount) {
        final Payment payment = new Payment(new PaymentId(Long.toString(amount)), amount);
        payments.save(payment);
        return payment.id().value();
    }
}
