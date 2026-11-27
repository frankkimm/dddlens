package com.example.shop.adapter.out.payment;

import com.example.shop.application.port.out.PaymentPort;
import com.example.shop.domain.InvoiceId;
import com.example.shop.domain.common.Money;

/**
 * Requests payments from the payment system.
 */
public class PaymentClientAdapter implements PaymentPort {

    private final PaymentRestClient client;

    /**
     * Creates the adapter.
     *
     * @param client REST client of the payment system
     */
    public PaymentClientAdapter(final PaymentRestClient client) {
        this.client = client;
    }

    @Override
    public void charge(final InvoiceId invoice, final Money amount) {
        client.pay(invoice.value());
    }
}
