package com.example.order;

/**
 * A line of an order.
 *
 * @param product the product
 * @param amount  the amount in cent
 */
public record OrderLine(String product, long amount) {
}
