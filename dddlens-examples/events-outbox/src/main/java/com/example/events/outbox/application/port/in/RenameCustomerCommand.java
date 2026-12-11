package com.example.events.outbox.application.port.in;

/**
 * Gives a customer a new name.
 *
 * @param customer identifier of the customer
 * @param name     the new name
 */
public record RenameCustomerCommand(String customer, String name) {
}
