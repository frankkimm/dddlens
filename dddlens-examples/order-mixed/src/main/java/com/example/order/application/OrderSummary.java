package com.example.order.application;

import com.example.order.domain.Money;
import com.example.order.domain.OrderId;

/**
 * Summary of an order for lists.
 *
 * @param orderId the order
 * @param total   the total
 */
public record OrderSummary(OrderId orderId, Money total) {
}
