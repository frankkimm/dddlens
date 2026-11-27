package com.example.shop.client.payment.model;

/**
 * Result of a payment request.
 *
 * @param transaction transaction number
 * @param status      status
 */
public record PaymentResponse(String transaction, PaymentStatus status) {
}
