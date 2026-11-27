package com.example.shop.api.rest;

import com.example.shop.api.rest.model.OrderResponse;
import com.example.shop.api.rest.model.PlaceOrderRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * REST interface of the orders, as an API generator would create it.
 */
@Path("/orders")
public interface OrdersApi {

    /**
     * Places an order.
     *
     * @param request the request
     * @return the placed order
     */
    @POST
    OrderResponse placeOrder(PlaceOrderRequest request);

    /**
     * Reads an order.
     *
     * @param id identity value
     * @return the order
     */
    @GET
    @Path("/{id}")
    OrderResponse getOrder(@PathParam("id") String id);
}
