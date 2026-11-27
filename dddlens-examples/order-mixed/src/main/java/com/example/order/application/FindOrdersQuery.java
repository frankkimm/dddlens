package com.example.order.application;


/**
 * Query for the orders of a customer.
 *
 * @param customer the customer
 */
public record FindOrdersQuery(String customer) {
}
