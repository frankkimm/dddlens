package com.example.events.outbox.domain;

/**
 * A customer got a new name.
 *
 * @param customer identifier of the customer
 * @param name     the new name
 */
public record CustomerRenamed(String customer, String name) {
}
