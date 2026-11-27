package com.example.shop.billing.application;

import com.example.shop.billing.domain.InvoiceId;

/**
 * Creates the invoice for a product.
 */
public interface CreateInvoice {

    /**
     * Creates the invoice.
     *
     * @param product the number of the product
     * @return the identity of the invoice
     */
    InvoiceId create(long product);
}
