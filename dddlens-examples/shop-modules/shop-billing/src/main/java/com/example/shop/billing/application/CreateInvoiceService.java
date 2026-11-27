package com.example.shop.billing.application;

import com.example.shop.billing.domain.Invoice;
import com.example.shop.billing.domain.InvoiceId;
import com.example.shop.catalog.application.FindProduct;
import com.example.shop.catalog.domain.ProductId;

/**
 * Creates invoices over the price the catalog names.
 */
public class CreateInvoiceService implements CreateInvoice {

    private final FindProduct catalog;

    private final Invoices invoices;

    /**
     * Creates the service.
     *
     * @param catalog  the catalog
     * @param invoices store of the invoices
     */
    public CreateInvoiceService(final FindProduct catalog, final Invoices invoices) {
        this.catalog = catalog;
        this.invoices = invoices;
    }

    @Override
    public InvoiceId create(final long product) {
        final Invoice invoice = new Invoice(new InvoiceId(product), catalog.find(new ProductId(product)).price());
        invoices.save(invoice);
        return invoice.id();
    }
}
