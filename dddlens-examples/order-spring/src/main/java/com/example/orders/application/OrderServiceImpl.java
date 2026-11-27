package com.example.orders.application;

import com.example.orders.domain.Order;
import com.example.orders.domain.OrderId;
import java.util.List;
import java.util.Optional;

/**
 * Places orders: charges them at the billing system and tells others about them.
 */
public class OrderServiceImpl implements OrderService {

    private final Payments payments;

    private final OrderEvents events;

    /**
     * Creates the service.
     *
     * @param payments charging
     * @param events   events of the orders
     */
    public OrderServiceImpl(final Payments payments, final OrderEvents events) {
        this.payments = payments;
        this.events = events;
    }

    @Override
    public Optional<Order> find(final OrderId id) {
        return Optional.empty();
    }

    @Override
    public List<Order> all() {
        return List.of();
    }

    @Override
    public Order place(final long amount) {
        final Order order = new Order(new OrderId(amount), amount);
        Optional.of(amount).filter(value -> value > 0).ifPresent(new Charge(payments)::apply);
        events.placed(order.id().value());
        return order;
    }

    /**
     * Charges an order. The outer class refers to its private method: javac refers to the method directly, the
     * Eclipse compiler to a synthetic access method, and both give the same use case.
     */
    static final class Charge {

        private final Payments payments;

        Charge(final Payments payments) {
            this.payments = payments;
        }

        private void apply(final long amount) {
            payments.charge(amount);
        }
    }
}
