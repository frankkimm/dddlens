package com.example.returns.domain;

/**
 * A request to return goods.
 *
 * @param id      identifier
 * @param orderId the order
 */
public record ReturnRequest(String id, String orderId) {
}
