package com.example.shop.application;

import com.example.shop.domain.OrderId;
import com.example.shop.domain.common.Money;

/**
 * Invoices an order.
 *
 * @param order  the order
 * @param amount the amount
 */
public record CreateInvoiceCommand(OrderId order, Money amount) {
}
