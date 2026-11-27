package com.example.order;

/**
 * Tells whether an order exists, without changing anything.
 */
public class CheckOrderService implements CheckOrder {

    private final Orders orders;

    /**
     * Creates the service.
     *
     * @param orders storage of the orders
     */
    public CheckOrderService(final Orders orders) {
        this.orders = orders;
    }

    @Override
    public boolean exists(final long number) {
        return orders.exists(new OrderId(number));
    }
}
