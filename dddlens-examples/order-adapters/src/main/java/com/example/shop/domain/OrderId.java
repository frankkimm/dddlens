package com.example.shop.domain;

import java.util.UUID;

/**
 * Identity of an order.
 *
 * @param value the value
 */
public record OrderId(UUID value) {
}
