package com.example.shop.application.model;

import java.util.UUID;

/**
 * Read view of an order.
 *
 * @param id            identity value
 * @param customer      customer name
 * @param totalQuantity total quantity
 */
public record OrderSummary(UUID id, String customer, int totalQuantity) {
}
