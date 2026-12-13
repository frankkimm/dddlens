package com.example.invoicing.application.steps;

import com.example.invoicing.application.port.out.LedgerPort;
import com.example.invoicing.domain.Invoice;
import java.util.Map;

/**
 * Books an invoice in the ledger.
 */
public class BookInvoiceStep implements InvoiceStep {

    private final LedgerPort ledger;

    /**
     * Creates the step.
     *
     * @param ledger the ledger
     */
    public BookInvoiceStep(final LedgerPort ledger) {
        this.ledger = ledger;
    }

    @Override
    public String type() {
        return "invoice.book";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final boolean booked = ledger.book(new Invoice((String) variables.get("invoiceId"),
            ((Number) variables.get("amount")).longValue()));
        return Map.of("booked", booked);
    }
}
