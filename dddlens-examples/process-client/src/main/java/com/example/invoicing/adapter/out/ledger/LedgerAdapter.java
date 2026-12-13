package com.example.invoicing.adapter.out.ledger;

import com.example.invoicing.application.port.out.LedgerPort;
import com.example.invoicing.domain.Invoice;

/**
 * Books invoices over the REST interface of the ledger.
 */
public class LedgerAdapter implements LedgerPort {

    private final LedgerClient ledger;

    /**
     * Creates the adapter.
     *
     * @param ledger the client of the ledger
     */
    public LedgerAdapter(final LedgerClient ledger) {
        this.ledger = ledger;
    }

    @Override
    public boolean book(final Invoice invoice) {
        return ledger.book(invoice.id(), invoice.amount()).getStatus() != 409;
    }
}
