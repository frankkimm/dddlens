package com.example.invoicing.domain;

/**
 * Why an invoice cannot be booked; the code is the error the process catches.
 *
 * @param code    error code of the process
 * @param message text for people
 */
public record InvoiceFailure(String code, String message) {

    /** The invoice was rejected. */
    public static final String REJECTED = "INVOICE_REJECTED";

    /** The invoice was booked before; no model knows this error. */
    public static final String DUPLICATE = "INVOICE_DUPLICATE";
}
