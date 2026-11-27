package com.example.shop.adapter.out.payment;

import com.example.shop.application.port.out.PaymentPort;
import com.example.shop.domain.OrderId;

/**
 * Requests payments from the external payment service.
 */
public class PaymentClientAdapter implements PaymentPort {

    private final PaymentRestClient client;
    private final PaymentMapper mapper;

    /**
     * Creates the adapter.
     *
     * @param client REST client of the payment service
     * @param mapper maps the request
     */
    public PaymentClientAdapter(final PaymentRestClient client, final PaymentMapper mapper) {
        this.client = client;
        this.mapper = mapper;
    }

    @Override
    public void charge(final OrderId id, final int quantity) {
        client.pay(mapper.toRequest(id, quantity));
    }
}
