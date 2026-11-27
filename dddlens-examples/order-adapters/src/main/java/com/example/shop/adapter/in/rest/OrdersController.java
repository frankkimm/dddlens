package com.example.shop.adapter.in.rest;

import com.example.shop.api.rest.OrdersApi;
import com.example.shop.api.rest.model.OrderResponse;
import com.example.shop.api.rest.model.PlaceOrderRequest;
import com.example.shop.application.port.in.FindOrderQuery;
import com.example.shop.application.port.in.FindOrderUseCase;
import com.example.shop.application.port.in.PlaceOrderUseCase;
import com.example.shop.domain.OrderId;
import java.util.UUID;

/**
 * REST adapter of the orders.
 */
public class OrdersController implements OrdersApi {

    private final PlaceOrderUseCase placeOrder;
    private final FindOrderUseCase findOrder;
    private final OrderRestMapper mapper;

    /**
     * Creates the controller.
     *
     * @param placeOrder places orders
     * @param findOrder  finds orders
     * @param mapper     maps API models
     */
    public OrdersController(final PlaceOrderUseCase placeOrder, final FindOrderUseCase findOrder,
            final OrderRestMapper mapper) {
        this.placeOrder = placeOrder;
        this.findOrder = findOrder;
        this.mapper = mapper;
    }

    @Override
    public OrderResponse placeOrder(final PlaceOrderRequest request) {
        final OrderId id = placeOrder.execute(mapper.toCommand(request));
        return getOrder(id.value().toString());
    }

    @Override
    public OrderResponse getOrder(final String id) {
        return mapper.toResponse(findOrder.execute(new FindOrderQuery(new OrderId(UUID.fromString(id)))));
    }
}
