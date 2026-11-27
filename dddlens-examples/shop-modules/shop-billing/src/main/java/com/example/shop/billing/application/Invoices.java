package com.example.shop.billing.application;

import com.example.shop.billing.domain.Invoice;

/**
 * Stores the invoices.
 */
public interface Invoices {

    /**
     * Stores an invoice.
     *
     * @param invoice the invoice
     */
    void save(Invoice invoice);
}
