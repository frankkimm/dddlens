package com.example.shop.domain;

/**
 * Line of an order.
 *
 * @param product  product name
 * @param quantity quantity
 */
public record OrderLine(String product, int quantity) {
}
