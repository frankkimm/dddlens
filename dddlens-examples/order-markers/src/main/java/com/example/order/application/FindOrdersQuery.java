package com.example.order.application;

import io.domainlifecycles.domain.types.DomainCommand;

/**
 * Query for the orders of a customer.
 *
 * @param customer the customer
 */
public record FindOrdersQuery(String customer) implements DomainCommand {
}
