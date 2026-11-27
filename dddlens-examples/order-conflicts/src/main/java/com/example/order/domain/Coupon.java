package com.example.order.domain;

/**
 * Coupon; deliberately without role, so that it is reported as unassigned.
 *
 * @param code the code
 */
public record Coupon(String code) {
}
