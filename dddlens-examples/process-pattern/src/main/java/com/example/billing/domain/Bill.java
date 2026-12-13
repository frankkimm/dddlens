package com.example.billing.domain;

/**
 * A bill of a customer.
 *
 * @param id       identifier
 * @param customer the customer
 */
public record Bill(String id, String customer) {
}
