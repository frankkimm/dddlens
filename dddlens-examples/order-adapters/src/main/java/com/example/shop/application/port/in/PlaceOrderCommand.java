package com.example.shop.application.port.in;

import com.example.shop.domain.OrderLine;
import java.util.List;

/**
 * Command to place an order.
 *
 * @param customer customer name
 * @param lines    ordered lines
 */
public record PlaceOrderCommand(String customer, List<OrderLine> lines) {
}
