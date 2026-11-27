package com.example.payment.adapter.in.rest;

import com.example.payment.api.rest.PaymentApi;
import com.example.payment.api.rest.model.PaymentOrder;
import com.example.payment.api.rest.model.PaymentReceipt;
import com.example.payment.application.port.in.PayCommand;
import com.example.payment.application.port.in.PayUseCase;

/**
 * REST adapter of the payments.
 */
public class PaymentsController implements PaymentApi {

    private final PayUseCase pay;

    /**
     * Creates the controller.
     *
     * @param pay pays orders
     */
    public PaymentsController(final PayUseCase pay) {
        this.pay = pay;
    }

    @Override
    public PaymentReceipt pay(final PaymentOrder request) {
        return new PaymentReceipt(pay.execute(new PayCommand(request.order(), request.amount())).value().toString());
    }
}
