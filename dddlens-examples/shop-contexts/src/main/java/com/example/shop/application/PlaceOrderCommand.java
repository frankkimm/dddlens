package com.example.shop.application;

import com.example.shop.domain.common.Money;

/**
 * Places an order of one product.
 *
 * @param product product
 * @param price   price
 */
public record PlaceOrderCommand(String product, Money price) {
}
