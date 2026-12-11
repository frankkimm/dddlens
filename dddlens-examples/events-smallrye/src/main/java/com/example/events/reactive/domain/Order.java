package com.example.events.reactive.domain;

/**
 * An order of a customer.
 *
 * @param id       identifier
 * @param customer the customer
 */
public record Order(String id, String customer) {
}
