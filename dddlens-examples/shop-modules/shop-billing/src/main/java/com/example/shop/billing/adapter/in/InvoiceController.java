package com.example.shop.billing.adapter.in;

import com.example.shop.billing.application.CreateInvoice;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interface of the billing for the browser.
 */
@RestController
@RequestMapping("/invoices")
public class InvoiceController {

    private final CreateInvoice createInvoice;

    /**
     * Creates the controller.
     *
     * @param createInvoice the use case
     */
    public InvoiceController(final CreateInvoice createInvoice) {
        this.createInvoice = createInvoice;
    }

    /**
     * Creates the invoice for a product.
     *
     * @param product the number of the product
     * @return the number of the invoice
     */
    @PostMapping
    public long create(final long product) {
        return createInvoice.create(product).value();
    }
}
