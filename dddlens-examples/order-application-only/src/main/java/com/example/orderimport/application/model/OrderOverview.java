package com.example.orderimport.application.model;

/**
 * Overview of an imported order.
 *
 * @param orderNumber number of the order
 * @param product     product
 * @param price       price in cents
 */
public record OrderOverview(String orderNumber, String product, long price) {
}
