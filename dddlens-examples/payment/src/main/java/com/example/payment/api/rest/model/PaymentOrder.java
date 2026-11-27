package com.example.payment.api.rest.model;

/**
 * Request of the payment interface.
 *
 * @param order  reference of the order
 * @param amount amount in cent
 */
public record PaymentOrder(String order, long amount) {
}
