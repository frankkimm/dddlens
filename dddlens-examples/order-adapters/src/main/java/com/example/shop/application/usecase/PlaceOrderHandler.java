package com.example.shop.application.usecase;

import com.example.shop.application.port.in.PlaceOrderCommand;
import com.example.shop.application.port.in.PlaceOrderUseCase;
import com.example.shop.application.port.out.OrderRepository;
import com.example.shop.application.port.out.PaymentPort;
import com.example.shop.domain.Order;
import com.example.shop.domain.OrderId;
import java.util.UUID;

/**
 * Places an order and requests its payment.
 */
public class PlaceOrderHandler implements PlaceOrderUseCase {

    private final OrderRepository orders;
    private final PaymentPort payments;

    /**
     * Creates the handler.
     *
     * @param orders   orders
     * @param payments payments
     */
    public PlaceOrderHandler(final OrderRepository orders, final PaymentPort payments) {
        this.orders = orders;
        this.payments = payments;
    }

    @Override
    public OrderId execute(final PlaceOrderCommand command) {
        final Order order = Order.place(new OrderId(UUID.randomUUID()), command.customer(), command.lines());
        orders.save(order);
        payments.charge(order.id(), order.totalQuantity());
        return order.id();
    }
}
