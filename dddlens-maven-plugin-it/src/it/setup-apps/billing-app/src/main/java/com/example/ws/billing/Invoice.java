package com.example.ws.billing;

public class Invoice {

    private final InvoiceId invoiceId;

    public Invoice(final InvoiceId invoiceId) {
        this.invoiceId = invoiceId;
    }

    public InvoiceId id() {
        return invoiceId;
    }
}
