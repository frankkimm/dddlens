package com.example.shop.application.port.in;

import com.example.shop.domain.OrderId;

/**
 * Query for one order.
 *
 * @param id identity of the order
 */
public record FindOrderQuery(OrderId id) {
}
