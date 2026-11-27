package com.example.shop.domain;

import com.example.shop.domain.common.Money;

/**
 * Invoice for an order.
 */
public class Invoice {

    private final InvoiceId invoiceId;
    private final OrderId order;
    private final Money amount;

    /**
     * Creates an invoice.
     *
     * @param invoiceId identity
     * @param order     invoiced order
     * @param amount    amount
     */
    public Invoice(final InvoiceId invoiceId, final OrderId order, final Money amount) {
        this.invoiceId = invoiceId;
        this.order = order;
        this.amount = amount;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public InvoiceId id() {
        return invoiceId;
    }

    /**
     * Returns the amount.
     *
     * @return the amount
     */
    public Money amount() {
        return amount;
    }
}
