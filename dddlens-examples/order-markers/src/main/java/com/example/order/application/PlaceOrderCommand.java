package com.example.order.application;

import com.example.order.domain.Address;
import io.domainlifecycles.domain.types.DomainCommand;
import java.util.List;

/**
 * Command to place an order.
 *
 * @param customer        the customer
 * @param products        the products
 * @param shippingAddress the shipping address
 */
public record PlaceOrderCommand(String customer, List<String> products, Address shippingAddress)
        implements DomainCommand {
}
