package com.example.shop.application;

import com.example.shop.application.port.out.InvoiceRepository;
import com.example.shop.application.port.out.PaymentPort;
import com.example.shop.domain.Invoice;
import com.example.shop.domain.InvoiceId;
import java.util.UUID;

/**
 * Use cases of the invoices.
 */
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final PaymentPort payments;

    /**
     * Creates the service.
     *
     * @param invoices stored invoices
     * @param payments payment system
     */
    public InvoiceService(final InvoiceRepository invoices, final PaymentPort payments) {
        this.invoices = invoices;
        this.payments = payments;
    }

    /**
     * Invoices an order and requests its payment.
     *
     * @param command the command
     * @return the identity of the invoice
     */
    public InvoiceId create(final CreateInvoiceCommand command) {
        final Invoice invoice = new Invoice(new InvoiceId(UUID.randomUUID().toString()), command.order(),
            command.amount());
        invoices.save(invoice);
        payments.charge(invoice.id(), invoice.amount());
        return invoice.id();
    }
}
