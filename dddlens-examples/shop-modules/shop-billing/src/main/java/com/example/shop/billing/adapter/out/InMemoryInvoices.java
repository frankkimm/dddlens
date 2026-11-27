package com.example.shop.billing.adapter.out;

import com.example.shop.billing.application.Invoices;
import com.example.shop.billing.domain.Invoice;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the invoices in memory.
 */
public class InMemoryInvoices implements Invoices {

    private final List<Invoice> stored = new ArrayList<>();

    @Override
    public void save(final Invoice invoice) {
        stored.add(invoice);
    }
}
