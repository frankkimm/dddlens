package com.example.order;

/**
 * Places orders and stores them.
 */
public class PlaceOrderService implements PlaceOrder {

    private final Orders orders;

    /**
     * Creates the service.
     *
     * @param orders storage of the orders
     */
    public PlaceOrderService(final Orders orders) {
        this.orders = orders;
    }

    @Override
    public OrderId place(final String product, final long amount) {
        final Order order = new Order(new OrderId(amount));
        order.add(new OrderLine(product, amount));
        orders.save(order);
        return order.id();
    }
}
