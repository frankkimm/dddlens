package com.example.payment.api.rest.model;

/**
 * Response of the payment interface.
 *
 * @param payment identity of the payment
 */
public record PaymentReceipt(String payment) {
}
