package com.example.invoicing.application.port.in;

/**
 * Starts the invoicing of an invoice.
 */
public interface StartInvoicingUseCase {

    /**
     * Starts the process.
     *
     * @param invoiceId the invoice
     * @param amount    amount in cent
     */
    void start(String invoiceId, long amount);
}
