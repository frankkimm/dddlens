package com.example.order.application;

import com.example.order.domain.Order;
import com.example.order.domain.OrderId;
import com.example.order.domain.OrderRepository;
import com.example.order.domain.PricingPolicy;
import io.domainlifecycles.domain.types.ApplicationService;
import java.util.List;
import java.util.UUID;

/**
 * Use cases around orders.
 */
public class OrderService implements ApplicationService {

    private final OrderRepository orderRepository;
    private final PricingPolicy pricingPolicy;
    private final OrderQueryPort orderQueryPort;

    /**
     * Creates the service.
     *
     * @param orderRepository orders
     * @param pricingPolicy   pricing
     * @param orderQueryPort  order summaries
     */
    public OrderService(final OrderRepository orderRepository, final PricingPolicy pricingPolicy,
            final OrderQueryPort orderQueryPort) {
        this.orderRepository = orderRepository;
        this.pricingPolicy = pricingPolicy;
        this.orderQueryPort = orderQueryPort;
    }

    /**
     * Places an order.
     *
     * @param command the command
     * @return the identity of the new order
     */
    public OrderId placeOrder(final PlaceOrderCommand command) {
        final Order order = new Order(new OrderId(UUID.randomUUID().toString()), command.shippingAddress());
        pricingPolicy.priceOf(order);
        order.place();
        orderRepository.save(order);
        return order.id();
    }

    /**
     * Finds the orders of a customer.
     *
     * @param query the query
     * @return the summaries
     */
    public List<OrderSummary> findOrders(final FindOrdersQuery query) {
        return orderQueryPort.findSummaries(query.customer());
    }
}
