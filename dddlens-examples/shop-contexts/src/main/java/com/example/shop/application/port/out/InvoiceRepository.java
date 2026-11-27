package com.example.shop.application.port.out;

import com.example.shop.domain.Invoice;

/**
 * Stores invoices.
 */
public interface InvoiceRepository {

    /**
     * Saves an invoice.
     *
     * @param invoice the invoice
     */
    void save(Invoice invoice);
}
