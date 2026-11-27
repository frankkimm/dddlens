package com.example.shop.billing.domain;

import com.example.shop.shared.domain.Money;

/**
 * An invoice over an amount.
 */
public class Invoice {

    private final InvoiceId id;

    private final Money amount;

    /**
     * Creates an invoice.
     *
     * @param id     its identity
     * @param amount its amount
     */
    public Invoice(final InvoiceId id, final Money amount) {
        this.id = id;
        this.amount = amount;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public InvoiceId id() {
        return id;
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
