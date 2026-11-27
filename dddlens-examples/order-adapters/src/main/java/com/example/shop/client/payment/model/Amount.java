package com.example.shop.client.payment.model;

/**
 * Amount in the smallest unit of a currency.
 *
 * @param value    value
 * @param currency currency code
 */
public record Amount(long value, String currency) {
}
