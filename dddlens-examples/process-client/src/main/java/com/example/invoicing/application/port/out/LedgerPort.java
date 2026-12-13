package com.example.invoicing.application.port.out;

import com.example.invoicing.domain.Invoice;

/**
 * The ledger of the accounting.
 */
public interface LedgerPort {

    /**
     * Books an invoice.
     *
     * @param invoice the invoice
     * @return {@code false} if it was booked before
     */
    boolean book(Invoice invoice);
}
