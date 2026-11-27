package com.example.payment.application.port.in;

/**
 * Request to pay an order.
 *
 * @param order  reference of the order
 * @param amount amount in cent
 */
public record PayCommand(String order, long amount) {
}
