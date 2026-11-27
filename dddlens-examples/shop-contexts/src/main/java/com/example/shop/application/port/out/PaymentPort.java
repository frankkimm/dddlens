package com.example.shop.application.port.out;

import com.example.shop.domain.InvoiceId;
import com.example.shop.domain.common.Money;

/**
 * Requests the payment of an invoice.
 */
public interface PaymentPort {

    /**
     * Charges an amount.
     *
     * @param invoice the invoice
     * @param amount  the amount
     */
    void charge(InvoiceId invoice, Money amount);
}
