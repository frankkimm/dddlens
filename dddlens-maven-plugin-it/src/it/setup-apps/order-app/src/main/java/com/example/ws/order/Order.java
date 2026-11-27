package com.example.ws.order;

public class Order {

    private final OrderId orderId;

    public Order(final OrderId orderId) {
        this.orderId = orderId;
    }

    public OrderId id() {
        return orderId;
    }
}
