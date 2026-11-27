package com.example.shop.adapter.in.rest;

import com.example.shop.api.rest.model.OrderResponse;
import com.example.shop.api.rest.model.PlaceOrderRequest;
import com.example.shop.application.model.OrderSummary;
import com.example.shop.application.port.in.PlaceOrderCommand;
import org.mapstruct.Mapper;

/**
 * Maps the API models of the orders.
 */
@Mapper
public interface OrderRestMapper {

    /**
     * Maps a request to a command.
     *
     * @param request the request
     * @return the command
     */
    PlaceOrderCommand toCommand(PlaceOrderRequest request);

    /**
     * Maps a summary to a response.
     *
     * @param summary the summary
     * @return the response
     */
    OrderResponse toResponse(OrderSummary summary);
}
