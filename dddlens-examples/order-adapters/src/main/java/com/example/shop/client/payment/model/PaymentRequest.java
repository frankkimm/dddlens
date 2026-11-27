package com.example.shop.client.payment.model;

/**
 * Payment request of the payment service.
 *
 * @param reference order reference
 * @param amount    charged amount
 */
public record PaymentRequest(String reference, Amount amount) {
}
