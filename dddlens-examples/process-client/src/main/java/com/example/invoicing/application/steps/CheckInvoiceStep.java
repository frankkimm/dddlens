package com.example.invoicing.application.steps;

import java.util.Map;

/**
 * Checks an invoice.
 */
public class CheckInvoiceStep implements InvoiceStep {

    @Override
    public String type() {
        return "invoice.check";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        return Map.of("checked", Boolean.TRUE);
    }
}
