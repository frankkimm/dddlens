package com.example.orders.outbound;

import com.example.orders.application.Payments;
import com.example.orders.client.PaymentClient;

/**
 * Charges payments through the REST interface of the billing system.
 */
public class PaymentAdapter implements Payments {

    private final PaymentClient client;

    /**
     * Creates the adapter.
     *
     * @param client client of the billing system
     */
    public PaymentAdapter(final PaymentClient client) {
        this.client = client;
    }

    @Override
    public void charge(final long amount) {
        client.pay(amount);
    }
}
